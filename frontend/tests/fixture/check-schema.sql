-- 仅供 BrowserCheck 的 H2 内存库使用。向量和引用快照以 LONGTEXT 保留原始 JSON。
CREATE TABLE app_user (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(32) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    recovery_hash VARCHAR(255) NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE learning_document (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT REFERENCES app_user(id),
    original_name VARCHAR(255),
    storage_key VARCHAR(255),
    course_code VARCHAR(10),
    file_size BIGINT,
    status VARCHAR(20),
    created_at TIMESTAMP
);

CREATE TABLE document_chunk (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    document_id BIGINT NOT NULL REFERENCES learning_document(id) ON DELETE CASCADE,
    page_number INT NOT NULL,
    chunk_number INT NOT NULL,
    content TEXT NOT NULL,
    UNIQUE (document_id, page_number, chunk_number)
);

CREATE TABLE document_embedding (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    chunk_id BIGINT NOT NULL REFERENCES document_chunk(id) ON DELETE CASCADE,
    model_name VARCHAR(128) NOT NULL,
    dimension INT NOT NULL,
    embedding LONGTEXT NOT NULL,
    UNIQUE (chunk_id, model_name)
);

CREATE TABLE qa_history (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    mode VARCHAR(8) NOT NULL,
    document_id BIGINT,
    document_name VARCHAR(255),
    question TEXT NOT NULL,
    answer TEXT NOT NULL,
    citations LONGTEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CHECK (
        (mode = 'CHAT' AND document_id IS NULL AND document_name IS NULL) OR
        (mode = 'RAG' AND document_id IS NOT NULL AND document_name IS NOT NULL)
    )
);
