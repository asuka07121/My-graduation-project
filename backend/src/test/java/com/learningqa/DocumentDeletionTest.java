package com.learningqa;

import com.learningqa.service.DocumentDeletionService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.sql.init.schema-locations=classpath:test-identity.sql",
        "spring.datasource.url=jdbc:h2:mem:document_deletion;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa", "spring.datasource.password="
})
@AutoConfigureMockMvc
class DocumentDeletionTest {
    @TempDir static Path directory;

    @DynamicPropertySource
    static void storage(DynamicPropertyRegistry properties) {
        properties.add("app.storage.directory", () -> directory.toString());
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired JwtEncoder encoder;
    @Autowired DocumentDeletionService deletion;
    @Autowired TransactionTemplate transactions;

    @BeforeAll
    static void schema(@Autowired JdbcTemplate jdbc) {
        jdbc.execute("""
                CREATE TABLE learning_document (id BIGINT PRIMARY KEY, user_id BIGINT, shared BOOLEAN DEFAULT FALSE,
                    storage_key VARCHAR(255))
                """);
        jdbc.execute("""
                CREATE TABLE document_chunk (id BIGINT PRIMARY KEY,
                    document_id BIGINT REFERENCES learning_document(id) ON DELETE CASCADE)
                """);
        jdbc.execute("""
                CREATE TABLE document_embedding (id BIGINT PRIMARY KEY,
                    chunk_id BIGINT REFERENCES document_chunk(id) ON DELETE CASCADE)
                """);
        jdbc.execute("CREATE TABLE qa_history (document_id BIGINT, citations TEXT)");
    }

    private void add(long id, String key) {
        jdbc.update("INSERT INTO learning_document (id,user_id,storage_key) VALUES (?, 7, ?)", id, key);
    }

    private int count(long id) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM learning_document WHERE id = ?", Integer.class, id);
    }

    @Test
    void onlyOwnerCanDeleteAndKeepsHistory() throws Exception {
        String filename = UUID.randomUUID() + ".pdf";
        Path pdf = Files.writeString(directory.resolve(filename), "original");
        add(1, filename);
        jdbc.update("INSERT INTO document_chunk VALUES (10, 1)");
        jdbc.update("INSERT INTO document_embedding VALUES (20, 10)");
        jdbc.update("INSERT INTO qa_history VALUES (1, '[{\"number\":2}]')");
        String path = "/api/documents/1";
        String owner = TestTokens.bearer(encoder, 600, 7);
        mvc.perform(delete(path)).andExpect(status().isUnauthorized());
        mvc.perform(delete(path).param("userId", "7")
                        .header("Authorization", TestTokens.bearer(encoder, 600, 8)))
                .andExpect(status().isNotFound());
        assertEquals(1, count(1));
        assertEquals("original", Files.readString(pdf));

        mvc.perform(delete(path).header("Authorization", owner)).andExpect(status().isNoContent());
        assertFalse(Files.exists(pdf));
        try (var remaining = Files.list(directory)) {
            assertTrue(remaining.noneMatch(p -> p.getFileName().toString().startsWith(filename)));
        }
        assertEquals(0, count(1));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM document_chunk WHERE id = 10", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM document_embedding WHERE id = 20", Integer.class));
        assertEquals("[{\"number\":2}]", jdbc.queryForObject(
                "SELECT citations FROM qa_history WHERE document_id = 1", String.class));
        mvc.perform(delete(path).header("Authorization", owner)).andExpect(status().isNotFound());
    }

    @Test
    void rollbackRestoresFileAndRow() throws Exception {
        String filename = UUID.randomUUID() + ".pdf";
        Path pdf = Files.writeString(directory.resolve(filename), "rollback");
        add(2, filename);
        transactions.executeWithoutResult(status -> {
            deletion.delete(7, 2);
            assertEquals(0, count(2));
            status.setRollbackOnly();
        });
        assertEquals(1, count(2));
        assertEquals("rollback", Files.readString(pdf));
    }

    @Test
    void allowsRemovingAnOrphanButProtectsInvalidAndSharedFiles() throws Exception {
        add(3, UUID.randomUUID() + ".pdf");
        deletion.delete(7, 3);
        assertEquals(0, count(3));

        String filename = UUID.randomUUID() + ".pdf";
        Path pdf = Files.writeString(directory.resolve(filename), "keep");
        add(4, "../" + directory.getFileName() + "/" + filename);
        add(5, filename);
        jdbc.update("INSERT INTO learning_document (id,user_id,storage_key) VALUES (6, 8, ?)", filename);
        add(7, Files.createDirectory(directory.resolve(UUID.randomUUID() + ".pdf")).getFileName().toString());
        for (long id : new long[]{4, 5, 7}) {
            mvc.perform(delete("/api/documents/" + id)
                            .header("Authorization", TestTokens.bearer(encoder, 600, 7)))
                    .andExpect(status().is5xxServerError());
            assertEquals(1, count(id));
        }
        assertEquals("keep", Files.readString(pdf));
        assertEquals(1, count(6));
    }
}
