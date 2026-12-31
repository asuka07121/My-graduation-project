package com.learningqa;

import com.learningqa.document.DocumentChunker.DocumentChunk;
import com.learningqa.controller.LearningDocumentController;
import com.learningqa.document.DocumentChunker;
import com.learningqa.document.PdfTextExtractor;
import com.learningqa.entity.LearningDocument;
import com.learningqa.mapper.LearningDocumentMapper;
import com.learningqa.service.DocumentChunkPersistence;
import com.learningqa.service.DocumentDeletionService;
import com.learningqa.service.LearningDocumentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringJUnitConfig(DocumentChunkPersistenceTest.Config.class)
class DocumentChunkPersistenceTest {
    @Autowired private JdbcTemplate jdbc;
    @Autowired private DocumentChunkPersistence persistence;

    @BeforeEach
    void reset() {
        jdbc.execute("SET MODE MySQL");
        jdbc.execute("DROP TABLE IF EXISTS document_chunk");
        jdbc.execute("DROP TABLE IF EXISTS learning_document");
        jdbc.execute("CREATE TABLE learning_document (id BIGINT PRIMARY KEY, user_id BIGINT DEFAULT 7, status VARCHAR(20) DEFAULT 'UPLOADED')");
        new ResourceDatabasePopulator(new ClassPathResource("db/document-chunk.sql"))
                .execute(jdbc.getDataSource());
        jdbc.update("INSERT INTO learning_document (id) VALUES (1), (2)");
    }

    @Test
    void reprocessingReplacesOnlyTheSelectedDocument() {
        persistence.replace(7L, 2L, List.of(new DocumentChunk(1, 1, "其他资料")));
        var chunks = List.of(new DocumentChunk(1, 1, "进程"), new DocumentChunk(2, 1, "死锁"));
        persistence.replace(7L, 1L, chunks);
        persistence.replace(7L, 1L, chunks);

        assertEquals(List.of("进程", "死锁"), contents(1));
        assertEquals(List.of("其他资料"), contents(2));
        assertEquals("PROCESSING", jdbc.queryForObject("SELECT status FROM learning_document WHERE id=1", String.class));
    }

    @Test
    void failedInsertRestoresExistingChunks() {
        persistence.replace(7L, 1L, List.of(new DocumentChunk(1, 1, "旧片段")));

        jdbc.update("UPDATE learning_document SET status='READY' WHERE id=1");
        assertThrows(DuplicateKeyException.class, () -> persistence.replace(7L, 1L, List.of(
                new DocumentChunk(1, 1, "新片段"), new DocumentChunk(1, 1, "重复位置"))));

        assertEquals(List.of("旧片段"), contents(1));
        assertEquals("READY", jdbc.queryForObject("SELECT status FROM learning_document WHERE id=1", String.class));
    }

    @Test
    void postingTheSamplePdfTwiceLeavesThreeStoredChunks() throws Exception {
        Path pdf = Path.of("../output/pdf/os-study-notes.pdf").toAbsolutePath().normalize();
        var document = new LearningDocument();
        document.setId(1L);
        document.setStorageKey(pdf.getFileName().toString());
        var mapper = mock(LearningDocumentMapper.class);
        when(mapper.findOwned(7L, 1L)).thenReturn(document);

        var service = new LearningDocumentService(mapper, pdf.getParent().toString(),
                new PdfTextExtractor(), new DocumentChunker(), "bge-m3");
        var mvc = MockMvcBuilders.standaloneSetup(
                new LearningDocumentController(mock(DocumentDeletionService.class), service, persistence)).build();
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(post("/api/documents/1/chunks").principal(() -> "7"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.documentId").value(1))
                    .andExpect(jsonPath("$.chunkCount").value(3));
        }

        var stored = contents(1);
        assertEquals(3, stored.size());
        assertTrue(stored.stream().anyMatch(text -> text.contains("循环等待")));
    }

    private List<String> contents(long documentId) {
        return jdbc.queryForList("""
                SELECT content FROM document_chunk WHERE document_id = ?
                ORDER BY page_number, chunk_number
                """, String.class, documentId);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableTransactionManagement
    static class Config {
        @Bean(destroyMethod = "shutdown")
        EmbeddedDatabase database() {
            return new EmbeddedDatabaseBuilder().generateUniqueName(true)
                    .setType(EmbeddedDatabaseType.H2).build();
        }

        @Bean JdbcTemplate jdbc(EmbeddedDatabase database) {
            return new JdbcTemplate(database);
        }

        @Bean DataSourceTransactionManager transactionManager(EmbeddedDatabase database) {
            return new DataSourceTransactionManager(database);
        }

        @Bean DocumentChunkPersistence persistence(JdbcTemplate jdbc) {
            return new DocumentChunkPersistence(jdbc);
        }
    }
}
