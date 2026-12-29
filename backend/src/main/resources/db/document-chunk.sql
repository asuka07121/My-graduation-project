CREATE TABLE IF NOT EXISTS document_chunk (
    id BIGINT NOT NULL AUTO_INCREMENT,
    document_id BIGINT NOT NULL,
    page_number INT NOT NULL,
    chunk_number INT NOT NULL,
    content TEXT NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_chunk_position UNIQUE (document_id, page_number, chunk_number),
    CONSTRAINT fk_chunk_document FOREIGN KEY (document_id)
        REFERENCES learning_document (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
