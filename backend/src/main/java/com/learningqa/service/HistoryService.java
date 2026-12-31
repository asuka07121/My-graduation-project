package com.learningqa.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

@Service
public class HistoryService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public HistoryService(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    public record Summary(long id, String mode, Long documentId, String documentName,
                          String question, Instant createdAt) {}

    public record Detail(long id, String mode, Long documentId, String documentName, String question,
                         String answer, List<RagService.Citation> citations, Instant createdAt) {}

    public void saveChat(long userId, String question, String answer) {
        jdbc.update("""
                INSERT INTO qa_history (user_id, mode, question, answer, citations)
                VALUES (?, 'CHAT', ?, ?, '[]')
                """, userId, question, answer);
    }

    public void saveRag(long userId, long documentId, String question, RagService.Answer result) {
        String citations;
        try {
            citations = mapper.writeValueAsString(result.citations());
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("无法保存引用快照", e);
        }

        // 模型返回后再核对资料归属。文件名和当时引用的原文一起保留。
        int saved = jdbc.update("""
                INSERT INTO qa_history (user_id, mode, document_id, document_name, question, answer, citations)
                SELECT user_id, 'RAG', id, original_name, ?, ?, ?
                FROM learning_document WHERE id = ? AND user_id = ?
                """, question, result.answer(), citations, documentId, userId);
        if (saved == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "资料不存在");
        }
    }

    public List<Summary> list(long userId, Long beforeId, int limit, String mode) {
        if (mode != null && !mode.equals("CHAT") && !mode.equals("RAG")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "未知问答类型");
        }
        if (limit < 1 || limit > 100 || (beforeId != null && beforeId < 1)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "limit 应为 1 到 100，beforeId 必须为正数");
        }
        return jdbc.query("""
                SELECT id, mode, document_id, document_name, question, created_at
                FROM qa_history WHERE user_id = ? AND id < ? AND (? IS NULL OR mode = ?)
                ORDER BY id DESC LIMIT ?
                """, (rs, i) -> new Summary(rs.getLong("id"), rs.getString("mode"),
                rs.getObject("document_id", Long.class), rs.getString("document_name"),
                rs.getString("question"), rs.getTimestamp("created_at").toInstant()),
                userId, beforeId == null ? Long.MAX_VALUE : beforeId, mode, mode, limit);
    }

    public Detail detail(long userId, long id) {
        // 历史详情只读取快照，文档重建后仍然展示当时的证据。
        return jdbc.query("""
                SELECT id, mode, document_id, document_name, question, answer, citations, created_at
                FROM qa_history WHERE id = ? AND user_id = ?
                """, (rs, i) -> new Detail(rs.getLong("id"), rs.getString("mode"),
                rs.getObject("document_id", Long.class), rs.getString("document_name"),
                rs.getString("question"), rs.getString("answer"), readCitations(rs.getString("citations")),
                rs.getTimestamp("created_at").toInstant()), id, userId)
                .stream().findFirst().orElseThrow(this::notFound);
    }

    private List<RagService.Citation> readCitations(String json) {
        try {
            return mapper.readValue(json, new TypeReference<List<RagService.Citation>>() {});
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("无法读取引用快照", e);
        }
    }

    public void delete(long userId, long id) {
        if (jdbc.update("DELETE FROM qa_history WHERE id = ? AND user_id = ?", id, userId) == 0) {
            throw notFound();
        }
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "历史记录不存在");
    }
}
