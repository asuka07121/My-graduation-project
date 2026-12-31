-- 在 learning_qa 中执行一次。已有文档暂不分配账号，保留片段和向量。
CREATE TABLE IF NOT EXISTS app_user (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(32) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    recovery_hash VARCHAR(255) NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

ALTER TABLE learning_document ADD COLUMN user_id BIGINT NULL;
CREATE INDEX idx_document_owner ON learning_document (user_id, id);
ALTER TABLE learning_document ADD CONSTRAINT fk_document_owner
    FOREIGN KEY (user_id) REFERENCES app_user (id);
