package com.learningqa.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;

@Service
public class DocumentEmbeddingService {
    private final JdbcTemplate jdbc;
    private final EmbeddingService embeddingService;
    private final ObjectMapper mapper;
    private final TransactionTemplate transaction;

    public DocumentEmbeddingService(JdbcTemplate jdbc, EmbeddingService embeddingService,
                                    ObjectMapper mapper, TransactionTemplate transaction) {
        this.jdbc = jdbc;
        this.embeddingService = embeddingService;
        this.mapper = mapper;
        this.transaction = transaction;
    }

    public record BuildResult(long documentId, String model, int dimension, int embeddingCount) {}
    private record Chunk(long id, String content) {}
    private record Row(long chunkId, String json) {}

    public BuildResult build(long userId, long documentId) {
        List<Chunk> chunks = readChunks(userId, documentId);
        if (chunks.isEmpty()) {
            if (jdbc.queryForList("SELECT id FROM learning_document WHERE id = ? AND user_id = ?",
                    Long.class, documentId, userId).isEmpty()) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "资料不存在");
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT, "请先生成文档片段");
        }

        // 模型推理期间不占用数据库行锁。
        String model = embeddingService.modelName();
        List<Row> rows = new ArrayList<>();
        int dimension = 0;
        for (Chunk chunk : chunks) {
            try {
                double[] vector = embeddingService.embed(chunk.content());
                if (dimension != 0 && vector.length != dimension) {
                    throw new IllegalStateException("向量维度不一致");
                }
                dimension = vector.length;
                String json = mapper.writeValueAsString(vector);
                rows.add(new Row(chunk.id(), json));
            } catch (RestClientException | IllegalStateException | JsonProcessingException e) {
                // 只标记本轮片段。若别的请求已完成建库或替换了片段，旧请求不能改写新状态。
                jdbc.update("""
                        UPDATE learning_document SET status = 'FAILED'
                        WHERE id = ? AND user_id = ? AND status <> 'READY'
                          AND EXISTS (SELECT 1 FROM document_chunk WHERE document_id = ? AND id = ?)
                        """, documentId, userId, documentId, chunk.id());
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "片段向量化失败，请检查 Ollama", e);
            }
        }

        BuildResult result = new BuildResult(documentId, model, dimension, rows.size());
        transaction.executeWithoutResult(status -> replace(userId, result, chunks, rows));
        return result;
    }

    private List<Chunk> readChunks(long userId, long documentId) {
        return jdbc.query("""
                SELECT c.id, c.content FROM document_chunk c
                JOIN learning_document d ON d.id = c.document_id
                WHERE c.document_id = ? AND d.user_id = ?
                ORDER BY c.page_number, c.chunk_number
                """, (rs, i) -> new Chunk(rs.getLong("id"), rs.getString("content")), documentId, userId);
    }

    private void replace(long userId, BuildResult result, List<Chunk> chunks, List<Row> rows) {
        // 与片段重建使用同一把文档锁。推理期间若发生重新切分，拒绝写入旧结果。
        long id = result.documentId();
        var locked = jdbc.queryForList("SELECT id FROM learning_document WHERE id = ? AND user_id = ? FOR UPDATE",
                Long.class, id, userId);
        if (locked.isEmpty() || !chunks.equals(readChunks(userId, id))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "文档片段已变化，请重新生成向量");
        }
        jdbc.update("""
                DELETE FROM document_embedding WHERE model_name = ?
                AND chunk_id IN (SELECT id FROM document_chunk WHERE document_id = ?)
                """, result.model(), id);
        jdbc.batchUpdate("""
                INSERT INTO document_embedding (chunk_id, model_name, dimension, embedding)
                VALUES (?, ?, ?, ?)
                """, rows, 100, (statement, row) -> {
            statement.setLong(1, row.chunkId());
            statement.setString(2, result.model());
            statement.setInt(3, result.dimension());
            statement.setString(4, row.json());
        });
        jdbc.update("UPDATE learning_document SET status = 'READY' WHERE id = ? AND user_id = ?",
                id, userId);
    }
}
