CREATE TABLE learning_document (id BIGINT PRIMARY KEY, original_name VARCHAR(255),course_code VARCHAR(10));
CREATE TABLE document_embedding (chunk_id BIGINT PRIMARY KEY,model_name VARCHAR(128));
