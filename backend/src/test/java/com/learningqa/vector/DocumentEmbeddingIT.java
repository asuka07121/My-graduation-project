package com.learningqa.vector;

import com.learningqa.TestTokens;
import org.springframework.security.oauth2.jwt.JwtEncoder;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.learningqa.document.DocumentChunker;
import com.learningqa.document.PdfTextExtractor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.sql.init.schema-locations=classpath:test-identity.sql",
        "spring.datasource.url=jdbc:h2:mem:embeddingIT;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa", "spring.datasource.password="
})
@AutoConfigureMockMvc
class DocumentEmbeddingIT {
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JwtEncoder encoder;

    private String authorization() {
        return TestTokens.bearer(encoder, 600);
    }

    @Test
    void indexesSampleTwiceWithoutDuplicates() throws Exception {
        jdbc.execute("CREATE TABLE learning_document (id BIGINT PRIMARY KEY, user_id BIGINT, shared BOOLEAN DEFAULT FALSE, status VARCHAR(20))");
        jdbc.execute("CREATE TABLE document_chunk (id BIGINT PRIMARY KEY, document_id BIGINT, page_number INT, chunk_number INT, content TEXT)");
        // H2 用文本保存 JSON，下面反序列化验证每条向量。
        jdbc.execute("""
                CREATE TABLE document_embedding (chunk_id BIGINT REFERENCES document_chunk(id),
                    model_name VARCHAR(128), dimension INT, embedding TEXT, UNIQUE(chunk_id, model_name))
                """);
        String url = "/api/documents/1/embeddings";
        mvc.perform(post(url).header("Authorization", authorization())).andExpect(status().isNotFound());
        jdbc.update("INSERT INTO learning_document (id,user_id,status) VALUES (1, 7, 'PROCESSING')");
        mvc.perform(post(url).header("Authorization", authorization())).andExpect(status().isConflict());
        var pages = new PdfTextExtractor().extract(Path.of("../output/pdf/os-study-notes.pdf"));
        long id = 10;
        for (var chunk : new DocumentChunker().split(pages)) {
            jdbc.update("INSERT INTO document_chunk VALUES (?,1,?,?,?)",
                    id++, chunk.pageNumber(), chunk.chunkNumber(), chunk.text());
        }
        jdbc.update("INSERT INTO document_embedding VALUES (10,'other',1,'[1]')");
        for (int i = 0; i < 2; i++) {
            mvc.perform(post(url).header("Authorization", authorization())).andExpect(status().isOk())
                    .andExpect(jsonPath("$.documentId").value(1))
                    .andExpect(jsonPath("$.model").value("bge-m3"))
                    .andExpect(jsonPath("$.dimension").value(1024))
                    .andExpect(jsonPath("$.embeddingCount").value(3));
        }
        assertEquals("READY", jdbc.queryForObject("SELECT status FROM learning_document WHERE id=1", String.class));
        assertEquals(List.of(10L, 11L, 12L), jdbc.queryForList(
                "SELECT chunk_id FROM document_embedding WHERE model_name='bge-m3' ORDER BY chunk_id", Long.class));
        assertEquals(4, jdbc.queryForObject("SELECT COUNT(*) FROM document_embedding", Integer.class));
        for (String json : jdbc.queryForList("SELECT embedding FROM document_embedding WHERE model_name='bge-m3'", String.class)) {
            assertEquals(1024, mapper.readValue(json, double[].class).length);
        }

        var response = mvc.perform(post("/api/documents/1/search")
                    .header("Authorization", authorization()).contentType("application/json")
                        .content("""
                                {"question":"操作系统中死锁的四个必要条件是什么？","topK":2}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].documentId").value(1))
                .andExpect(jsonPath("$[0].pageNumber").value(1))
                .andReturn().getResponse();
        var hits = mapper.readTree(response.getContentAsByteArray());
        for (var hit : hits) {
            System.out.printf("retrieval: chunk=%d score=%.6f%n", hit.get("chunkId").asLong(), hit.get("score").asDouble());
        }
        assertTrue(hits.get(0).get("score").asDouble() >= hits.get(1).get("score").asDouble());
        assertTrue(hits.toString().contains("循环等待"));
    }

    @Test
    void rejectsInvalidSearchBeforeCallingModel() throws Exception {
        for (String body : List.of("{}", "{\"question\":\" \"}", "{\"question\":\"OS\",\"topK\":0}",
                "{\"question\":\"OS\",\"topK\":21}")) {
            mvc.perform(post("/api/documents/1/search")
                    .header("Authorization", authorization()).contentType("application/json").content(body))
                    .andExpect(status().isBadRequest());
        }
    }
}
