-- For a fresh empty database only. accounts.sql adds the owner column.
CREATE TABLE learning_document (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    original_name VARCHAR(255) NOT NULL,
    storage_key VARCHAR(255) NOT NULL UNIQUE,
    course_code VARCHAR(10) NOT NULL,
    file_size BIGINT NOT NULL CHECK (file_size >= 0),
    status VARCHAR(20) NOT NULL DEFAULT 'UPLOADED',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_document_status CHECK (status IN ('UPLOADED','PROCESSING','READY','FAILED')),
    INDEX idx_document_course_code(course_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
