-- 在 learning_qa 库中先创建 document_chunk，再执行本脚本。
CREATE TABLE IF NOT EXISTS document_embedding (
    id BIGINT NOT NULL AUTO_INCREMENT,
    chunk_id BIGINT NOT NULL,
    model_name VARCHAR(128) NOT NULL,
    dimension INT NOT NULL,
    embedding JSON NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_embedding_chunk_model UNIQUE (chunk_id, model_name),
    CONSTRAINT fk_embedding_chunk FOREIGN KEY (chunk_id)
        REFERENCES document_chunk (id) ON DELETE CASCADE,
    CONSTRAINT chk_embedding_shape CHECK (
        dimension > 0 AND JSON_TYPE(embedding) = 'ARRAY'
        AND JSON_LENGTH(embedding) = dimension
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
