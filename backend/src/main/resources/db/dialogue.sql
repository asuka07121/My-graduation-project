-- MySQL 8 / H2 MySQL mode, after study.sql. Run only once.
ALTER TABLE learning_document ADD COLUMN shared BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE qa_history ADD COLUMN thread_key VARCHAR(40);
ALTER TABLE qa_history ADD COLUMN previous_id BIGINT;
ALTER TABLE qa_history ADD COLUMN resolved_question TEXT;
UPDATE qa_history SET thread_key=CONCAT('old-',id);
CREATE INDEX ix_history_thread ON qa_history(user_id,thread_key,id);
CREATE UNIQUE INDEX uq_previous ON qa_history(previous_id);

-- No account, file, raw message or personal answer in the dashboard tables.
CREATE TABLE qa_topic (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 course_code VARCHAR(10) /*!80000 CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci */ NOT NULL,
 label VARCHAR(240) NOT NULL,
 model_name VARCHAR(128) NOT NULL,
 embedding LONGTEXT NOT NULL,
 state VARCHAR(12) DEFAULT 'NONE' NOT NULL,
 revision BIGINT DEFAULT 0 NOT NULL,
 verification LONGTEXT,
 solution_document BIGINT,
 FOREIGN KEY (solution_document) REFERENCES learning_document(id) ON DELETE SET NULL,
 updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
 UNIQUE(course_code,label)
);
CREATE TABLE qa_event (
 history_id BIGINT PRIMARY KEY,
 course_code VARCHAR(10),
 topic_id BIGINT,
 public_source BOOLEAN DEFAULT FALSE NOT NULL,
 insufficient BOOLEAN DEFAULT FALSE NOT NULL,
 rating INT DEFAULT 0 NOT NULL,
 reason VARCHAR(50),
 created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
 FOREIGN KEY (topic_id) REFERENCES qa_topic(id)
);
CREATE INDEX ix_event_topic ON qa_event(topic_id);
CREATE INDEX ix_event_created ON qa_event(created_at);
INSERT INTO qa_event(history_id,course_code,insufficient,created_at)
SELECT h.id,d.course_code,CASE WHEN h.mode='RAG' AND h.answer='当前资料不足以回答这个问题。' THEN TRUE ELSE FALSE END,h.created_at
FROM qa_history h LEFT JOIN learning_document d ON d.id=h.document_id;
