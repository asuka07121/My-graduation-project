package com.learningqa;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.learningqa.service.DeepSeekService;
import com.learningqa.service.EmbeddingService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:accounts;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa", "spring.datasource.password="
})
@AutoConfigureMockMvc
class AccountTest {
    @TempDir static Path folder;
    @DynamicPropertySource
    static void storage(DynamicPropertyRegistry properties) {
        properties.add("app.storage.directory", () -> folder.toString());
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper mapper;
    @MockitoBean EmbeddingService embeddings;
    @MockitoBean DeepSeekService deepSeek;

    @BeforeAll
    static void migrate(@Autowired JdbcTemplate jdbc) {
        jdbc.execute("""
                CREATE TABLE learning_document (id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    original_name VARCHAR(255), storage_key VARCHAR(255), course_code VARCHAR(10),
                    file_size BIGINT, status VARCHAR(20), created_at TIMESTAMP)
                """);
        jdbc.update("INSERT INTO learning_document (original_name) VALUES ('legacy.pdf')");
        new ResourceDatabasePopulator(new ClassPathResource("db/document-chunk.sql"),
                new ClassPathResource("db/accounts.sql")).execute(jdbc.getDataSource());
    }

    private ResultActions auth(String route, String username, String password) throws Exception {
        return mvc.perform(post("/api/auth/" + route).contentType("application/json")
                .content(mapper.writeValueAsBytes(Map.of("username", username, "password", password))));
    }

    private String registerAndLogin(String name) throws Exception {
        auth("register", name, "study-408-pass").andExpect(status().isCreated())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        var login = auth("login", name, "study-408-pass").andExpect(status().isOk())
                .andExpect(jsonPath("$.user.username").value(name))
                .andExpect(jsonPath("$.token").isNotEmpty()).andReturn().getResponse();
        return "Bearer " + mapper.readTree(login.getContentAsByteArray()).get("token").asText();
    }

    @Test
    void authenticatesAndRejectsInvalidCredentials() throws Exception {
        auth("register", "!", "short").andExpect(status().isBadRequest());
        String token = registerAndLogin("student");
        assertNotEquals("study-408-pass", jdbc.queryForObject(
                "SELECT password_hash FROM app_user WHERE username='student'", String.class));
        auth("register", "student", "study-408-pass").andExpect(status().isConflict());
        auth("login", "student", "wrong-password").andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.username").value("student"));
        mvc.perform(get("/api/documents").header("Authorization", token + "invalid"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/documents")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/chat")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/chat").header("Authorization", token)
                        .contentType("application/json").content("{\"question\":\" \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void logoutOnlyRevokesTheCurrentToken() throws Exception {
        String first = registerAndLogin("logout_test");
        var login = auth("login", "logout_test", "study-408-pass").andExpect(status().isOk())
                .andReturn().getResponse();
        String second = "Bearer " + mapper.readTree(login.getContentAsByteArray()).get("token").asText();
        mvc.perform(post("/api/auth/logout").header("Authorization", first))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/me").header("Authorization", first))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", second))
                .andExpect(status().isOk());
    }

    @Test
    void isolatesFilesChunksEmbeddingsAndModelRequests() throws Exception {
        String owner = registerAndLogin("alice");
        String other = registerAndLogin("bob");
        var file = new MockMultipartFile("file", "notes.pdf", "application/pdf",
                Files.readAllBytes(Path.of("../output/pdf/os-study-notes.pdf")));
        var response = mvc.perform(multipart("/api/documents/upload").file(file)
                .param("courseCode", "OS").param("userId", "999")
                .header("Authorization", owner)).andExpect(status().isOk())
                .andExpect(jsonPath("$.storageKey").doesNotExist()).andReturn().getResponse();
        long id = mapper.readTree(response.getContentAsByteArray()).get("id").asLong();
        String path = "/api/documents/" + id;
        mvc.perform(get("/api/documents").header("Authorization", owner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value((int) id));
        mvc.perform(get("/api/documents").header("Authorization", other))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        mvc.perform(get("/api/documents/1/pages").header("Authorization", owner))
                .andExpect(status().isNotFound());
        mvc.perform(post(path + "/chunks").header("Authorization", owner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.chunkCount").value(3));
        var originalIds = jdbc.queryForList("SELECT id FROM document_chunk WHERE document_id=? ORDER BY id",
                Long.class, id);

        for (String endpoint : List.of("/pages", "/chunks")) {
            mvc.perform(get(path + endpoint).header("Authorization", other)).andExpect(status().isNotFound());
        }
        for (String endpoint : List.of("/chunks", "/embeddings", "/search", "/ask")) {
            mvc.perform(post(path + endpoint).header("Authorization", other)
                    .contentType("application/json").content("{\"question\":\"死锁？\"}"))
                    .andExpect(status().isNotFound());
        }
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM document_chunk WHERE document_id=?", Integer.class, id));
        assertEquals(originalIds, jdbc.queryForList("SELECT id FROM document_chunk WHERE document_id=? ORDER BY id",
                Long.class, id));
        verifyNoInteractions(embeddings, deepSeek);
    }
}
