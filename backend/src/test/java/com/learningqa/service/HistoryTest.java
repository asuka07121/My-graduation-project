package com.learningqa.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.learningqa.TestTokens;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:history;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa", "spring.datasource.password="
})
@AutoConfigureMockMvc
@Transactional
class HistoryTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;
    @Autowired JwtEncoder encoder;
    @MockitoBean EmbeddingService embeddings;
    @MockitoBean DeepSeekService deepSeek;
    private String owner;
    private String other;

    @BeforeAll
    static void schema(@Autowired JdbcTemplate jdbc) {
        jdbc.execute("CREATE TABLE learning_document (id BIGINT PRIMARY KEY, original_name VARCHAR(255))");
        new ResourceDatabasePopulator(new ClassPathResource("db/accounts.sql"), new ClassPathResource("db/study.sql"),
                new ClassPathResource("db/document-chunk.sql"), new ClassPathResource("db/qa-history.sql"))
                .execute(jdbc.getDataSource());
        // H2 将 setString 传给 JSON 列时会额外包一层引号，测试库用文本模拟 MySQL 的 JSON 读写。
        jdbc.execute("ALTER TABLE qa_history ALTER COLUMN citations LONGTEXT NOT NULL");
        jdbc.execute("CREATE TABLE document_embedding (chunk_id BIGINT, model_name VARCHAR(128), dimension INT, embedding TEXT)");
    }

    @BeforeEach
    void fixtures() {
        owner = TestTokens.bearer(encoder, 300, 7);
        other = TestTokens.bearer(encoder, 300, 8);
        jdbc.update("INSERT INTO app_user(id,username,password_hash) VALUES (7,'alice','test'),(8,'bob','test')");
        jdbc.update("INSERT INTO learning_document(id,user_id,original_name) VALUES (1,7,'操作系统.pdf')");
        jdbc.update("INSERT INTO document_chunk(id,document_id,page_number,chunk_number,content) VALUES (11,1,3,2,'原文：互斥')");
        jdbc.update("INSERT INTO document_embedding VALUES(11,'test',2,'[1,0]')");
        when(embeddings.modelName()).thenReturn("test");
        when(embeddings.embed("死锁？")).thenReturn(new double[]{1, 0});
    }

    private ResultActions ask(String path, String token) throws Exception {
        return mvc.perform(post(path).header("Authorization", token).contentType("application/json")
                .content("{\"question\":\" 死锁？ \",\"userId\":8}"));
    }

    private JsonNode list(String query) throws Exception {
        var response = mvc.perform(get("/api/history" + query).header("Authorization", owner))
                .andExpect(status().isOk()).andReturn().getResponse();
        return mapper.readTree(response.getContentAsByteArray());
    }

    @Test
    void snapshotSurvivesReplacementAndDeletion() throws Exception {
        when(deepSeek.complete(anyString(), anyString())).thenReturn("互斥[1]。");
        var response = ask("/api/documents/1/ask", owner).andExpect(status().isOk()).andReturn().getResponse();
        JsonNode citations = mapper.readTree(response.getContentAsByteArray()).get("citations");
        assertEquals("原文：互斥", citations.get(0).get("content").asText());
        long id = list("").get(0).get("id").asLong();

        jdbc.update("DELETE FROM document_chunk WHERE document_id=1");
        jdbc.update("INSERT INTO document_chunk VALUES (21,1,3,2,'新内容')");
        for (int step = 0; step < 2; step++) {
            if (step == 1) jdbc.update("DELETE FROM learning_document WHERE id=1");
            var detail = mvc.perform(get("/api/history/" + id).header("Authorization", owner))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.mode").value("RAG"))
                    .andExpect(jsonPath("$.documentName").value("操作系统.pdf"))
                    .andExpect(jsonPath("$.answer").value("互斥[1]。")).andReturn().getResponse();
            assertEquals(citations, mapper.readTree(detail.getContentAsByteArray()).get("citations"));
        }
        verify(deepSeek, times(1)).complete(anyString(), anyString());
    }

    @Test
    void isolatesListDetailAndDelete() throws Exception {
        when(deepSeek.ask("死锁？")).thenReturn("普通回答");
        ask("/api/chat", owner).andExpect(status().isOk());
        var first = list("").get(0);
        assertEquals("CHAT", first.get("mode").asText());
        assertEquals("死锁？", first.get("question").asText());
        String path = "/api/history/" + first.get("id").asLong();
        mvc.perform(get("/api/history")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/history?userId=7").header("Authorization", other))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        mvc.perform(get(path).header("Authorization", other)).andExpect(status().isNotFound());
        mvc.perform(delete(path).header("Authorization", other)).andExpect(status().isNotFound());
        mvc.perform(get(path).header("Authorization", owner)).andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("普通回答")).andExpect(jsonPath("$.createdAt").exists())
                .andExpect(jsonPath("$.citations").isArray()).andExpect(jsonPath("$.citations").isEmpty());
        mvc.perform(delete(path).header("Authorization", owner)).andExpect(status().isNoContent());
        assertEquals(0, list("").size());
    }

    @Test
    void paginatesAndKeepsInsufficientEvidenceWithoutFakeCitations() throws Exception {
        when(deepSeek.ask("死锁？")).thenReturn("普通回答");
        ask("/api/chat", owner).andExpect(status().isOk());
        when(deepSeek.complete(anyString(), anyString())).thenReturn("当前资料不足以回答这个问题。");
        ask("/api/documents/1/ask", owner).andExpect(status().isOk());
        var latest = list("?limit=1");
        assertEquals(1, latest.size());
        assertEquals("RAG", latest.get(0).get("mode").asText());
        long id = latest.get(0).get("id").asLong();
        mvc.perform(get("/api/history/" + id).header("Authorization", owner))
                .andExpect(jsonPath("$.citations").isEmpty());
        assertEquals("CHAT", list("?beforeId=" + id).get(0).get("mode").asText());
        mvc.perform(get("/api/history?limit=0").header("Authorization", owner)).andExpect(status().isBadRequest());
    }

    @Test
    void filtersBeforePaginationAndScopesToCurrentUser() throws Exception {
        when(deepSeek.ask("死锁？")).thenReturn("普通回答");
        when(deepSeek.complete(anyString(), anyString())).thenReturn("当前资料不足以回答这个问题。");
        for (int i = 0; i < 2; i++) {
            ask("/api/chat", owner).andExpect(status().isOk());
            ask("/api/documents/1/ask", owner).andExpect(status().isOk());
        }
        ask("/api/chat", other).andExpect(status().isOk());
        var all = list("");
        assertEquals(4, all.size());
        var first = list("?mode=CHAT&limit=1");
        assertEquals(all.get(1), first.get(0));
        var next = list("?mode=CHAT&limit=1&beforeId=" + first.get(0).get("id").asLong());
        assertEquals(all.get(3), next.get(0));
        assertEquals(2, list("?mode=RAG").size());
        assertEquals(2, list("?mode=CHAT").size());
        mvc.perform(get("/api/history?mode=SEARCH").header("Authorization", owner))
                .andExpect(status().isBadRequest());
    }

    @Test
    void noHistoryForRejectedRequestsOrInvalidModelOutput() throws Exception {
        ask("/api/documents/1/ask", other).andExpect(status().isNotFound());
        when(deepSeek.complete(anyString(), anyString())).thenReturn("无效引用[5]");
        ask("/api/documents/1/ask", owner).andExpect(status().isBadGateway());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM qa_history", Integer.class));
    }
}
