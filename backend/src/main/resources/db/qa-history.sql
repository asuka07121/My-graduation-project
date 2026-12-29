-- 在 learning_qa 库执行，需先有 app_user 表。每条记录对应一次已完成的问答。
CREATE TABLE IF NOT EXISTS qa_history (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    mode VARCHAR(8) NOT NULL,
    document_id BIGINT NULL,
    document_name VARCHAR(255) NULL,
    question TEXT NOT NULL,
    answer TEXT NOT NULL,
    citations JSON NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_history_owner (user_id, id),
    CONSTRAINT fk_history_user FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE,
    CONSTRAINT chk_history_source CHECK (
        (mode = 'CHAT' AND document_id IS NULL AND document_name IS NULL) OR
        (mode = 'RAG' AND document_id IS NOT NULL AND document_name IS NOT NULL)
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
