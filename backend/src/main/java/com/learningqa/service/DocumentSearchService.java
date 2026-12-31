package com.learningqa.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.learningqa.vector.VectorMath;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.util.Comparator;
import java.util.List;

@Service
public class DocumentSearchService {
    private final JdbcTemplate jdbc;
    private final EmbeddingService embeddingService;
    private final ObjectMapper mapper;

    public DocumentSearchService(JdbcTemplate jdbc, EmbeddingService embeddingService, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.embeddingService = embeddingService;
        this.mapper = mapper;
    }

    public record Hit(long documentId, long chunkId, int pageNumber, int chunkNumber,
                      String content, double score) {}

    public List<Hit> search(long userId, long documentId, String question, int topK) {
        if (question == null || question.isBlank() || question.length() > 2000 || topK < 1 || topK > 20) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "问题长度应为 1 到 2000，topK 应为 1 到 20");
        }
        if (jdbc.queryForList("SELECT id FROM learning_document WHERE id = ? AND (user_id = ? OR shared=TRUE)",
                Long.class, documentId, userId).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "资料不存在");
        }

        // 每次检索只为问题生成一次向量，资料向量直接从数据库读取。
        double[] questionVector;
        try {
            questionVector = embeddingService.embed(question.strip());
        } catch (RestClientException | IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "问题向量化失败，请检查 Ollama", e);
        }

        List<Hit> hits = jdbc.query("""
                SELECT c.id, c.page_number, c.chunk_number, c.content, e.embedding, e.dimension
                FROM document_chunk c
                JOIN learning_document d ON d.id = c.document_id
                LEFT JOIN document_embedding e ON e.chunk_id = c.id AND e.model_name = ?
                WHERE c.document_id = ? AND (d.user_id = ? OR d.shared=TRUE)
                """, (rs, i) -> {
            String json = rs.getString("embedding");
            if (json == null || rs.getInt("dimension") != questionVector.length) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "请为当前模型重新生成文档向量");
            }
            try {
                double[] chunkVector = mapper.readValue(json, double[].class);
                double score = VectorMath.cosineSimilarity(questionVector, chunkVector);
                return new Hit(documentId, rs.getLong("id"), rs.getInt("page_number"),
                        rs.getInt("chunk_number"), rs.getString("content"), score);
            } catch (JsonProcessingException | IllegalArgumentException e) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "存储的向量无效，请重新生成", e);
            }
        }, embeddingService.modelName(), documentId, userId);
        if (hits.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "请先生成文档片段和向量");
        }

        // 分数相同时按原文顺序排列，方便重复实验和引用。
        hits.sort(Comparator.comparingDouble(Hit::score).reversed()
                .thenComparingInt(Hit::pageNumber).thenComparingInt(Hit::chunkNumber));
        return hits.stream().limit(topK).toList();
    }
}
