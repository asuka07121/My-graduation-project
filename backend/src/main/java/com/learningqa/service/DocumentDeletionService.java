package com.learningqa.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

@Service
public class DocumentDeletionService {
    private static final Logger log = LoggerFactory.getLogger(DocumentDeletionService.class);
    private static final Pattern STORAGE_KEY = Pattern.compile(
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.pdf");

    private final JdbcTemplate jdbc;
    private final Path directory;

    public DocumentDeletionService(JdbcTemplate jdbc, @Value("${app.storage.directory}") String directory) {
        this.jdbc = jdbc;
        this.directory = Path.of(directory).toAbsolutePath().normalize();
    }

    @Transactional
    public void delete(long userId, long documentId) {
        // 如果绕过了 Spring 事务代理，禁止执行不可恢复的文件操作。
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || !TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("删除资料需要数据库事务");
        }
        // 与重新切分、写入向量共用文档行锁。未命中时不接触文件系统。
        var keys = jdbc.queryForList("""
                SELECT storage_key FROM learning_document WHERE id = ? AND user_id = ? FOR UPDATE
                """, String.class, documentId, userId);
        if (keys.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "资料不存在");
        }

        String key = keys.get(0);
        if (key == null || !STORAGE_KEY.matcher(key).matches()
                || !jdbc.queryForList("SELECT id FROM learning_document WHERE storage_key = ? AND id <> ?",
                        Long.class, key, documentId).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "资料文件标识异常，已取消删除");
        }

        stageFile(key);
        // 外键级联删除片段和向量，qa_history 保存独立的文件名及引用快照。
        if (Boolean.TRUE.equals(jdbc.queryForObject("SELECT shared FROM learning_document WHERE id=?", Boolean.class, documentId))) {
            jdbc.update("""
                UPDATE qa_topic SET state='OPEN',revision=revision+1,verification=NULL,solution_document=NULL,
                updated_at=CURRENT_TIMESTAMP WHERE solution_document=?
                """,documentId);
        }
        if (jdbc.update("DELETE FROM learning_document WHERE id = ? AND user_id = ?", documentId, userId) != 1) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "资料不存在");
        }
    }

    private void stageFile(String key) {
        Path pdf = directory.resolve(key);
        Path pending = directory.resolve(key + ".deleting");
        try {
            if (!directory.toRealPath().equals(directory) || Files.exists(pending, NOFOLLOW_LINKS)) {
                throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "资料存储路径异常，已取消删除");
            }
            if (Files.notExists(pdf, NOFOLLOW_LINKS)) {
                return; // 已丢失的文件仍允许清理所属数据库记录。
            }
            if (!Files.isRegularFile(pdf, NOFOLLOW_LINKS) || !pdf.toRealPath().equals(pdf)) {
                throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "资料文件异常，已取消删除");
            }
            // 同目录改名，无须复制 PDF。文件被占用时数据库仍保持原状。
            Files.move(pdf, pending);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "无法移动资料，已取消删除", e);
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    Files.deleteIfExists(pending);
                } catch (IOException e) {
                    log.error("资料记录已删除，待清理文件 {}", pending, e);
                    throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "资料已移除，原文件清理失败", e);
                }
            }

            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    try {
                        Files.move(pending, pdf);
                    } catch (IOException e) {
                        log.error("事务未确认提交，请从 {} 恢复原文件", pending, e);
                    }
                }
            }
        });
    }
}
