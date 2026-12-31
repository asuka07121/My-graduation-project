package com.learningqa.service;

import com.learningqa.document.DocumentChunker.DocumentChunk;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class DocumentChunkPersistence {
    private final JdbcTemplate jdbc;

    public DocumentChunkPersistence(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public void replace(long userId, Long documentId, List<DocumentChunk> chunks) {
        // Lock the parent even on the first build, when no chunk rows exist.
        List<Long> documents = jdbc.queryForList(
                "SELECT id FROM learning_document WHERE id = ? AND user_id = ? FOR UPDATE",
                Long.class, documentId, userId);
        if (documents.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "资料不存在");
        }

        jdbc.update("DELETE FROM document_chunk WHERE document_id = ?", documentId);
        jdbc.batchUpdate("""
                INSERT INTO document_chunk (document_id, page_number, chunk_number, content)
                VALUES (?, ?, ?, ?)
                """, chunks, 100, (statement, chunk) -> {
            statement.setLong(1, documentId);
            statement.setInt(2, chunk.pageNumber());
            statement.setInt(3, chunk.chunkNumber());
            statement.setString(4, chunk.text());
        });
        // 旧向量随旧片段级联删除。片段和待生成向量的状态在同一事务提交。
        jdbc.update("UPDATE learning_document SET status = 'PROCESSING' WHERE id = ? AND user_id = ?",
                documentId, userId);
    }
}
