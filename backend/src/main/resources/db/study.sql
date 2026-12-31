-- Run once after accounts.sql and qa-history.sql. MySQL 8 / H2 MySQL mode.
ALTER TABLE app_user ADD COLUMN role_code VARCHAR(10) DEFAULT 'STUDENT' NOT NULL;
ALTER TABLE app_user ADD COLUMN enabled BOOLEAN DEFAULT TRUE NOT NULL;
ALTER TABLE app_user ADD COLUMN auth_version BIGINT DEFAULT 0 NOT NULL;

CREATE TABLE study_course (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(10) NOT NULL UNIQUE,
    name VARCHAR(50) NOT NULL UNIQUE,
    enabled BOOLEAN DEFAULT TRUE NOT NULL
);
INSERT INTO study_course(code,name) VALUES ('DS','数据结构'),('CO','计算机组成原理'),('OS','操作系统'),('CN','计算机网络');

CREATE TABLE study_folder (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    name VARCHAR(50) NOT NULL,
    UNIQUE(user_id,name),
    FOREIGN KEY(user_id) REFERENCES app_user(id)
);
CREATE TABLE study_entry (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    kind VARCHAR(10) NOT NULL,
    folder_id BIGINT,
    title VARCHAR(200) NOT NULL,
    body TEXT NOT NULL,
    snapshot LONGTEXT NOT NULL,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    FOREIGN KEY(user_id) REFERENCES app_user(id),
    FOREIGN KEY(folder_id) REFERENCES study_folder(id) ON DELETE SET NULL
);
CREATE INDEX ix_entry ON study_entry(user_id,kind,id);

-- 每次主动重练都有独立的作答记录。题目与证据随记录保存，来源删除不会级联。
CREATE TABLE study_attempt (
    id VARCHAR(36) PRIMARY KEY,
    user_id BIGINT NOT NULL,
    course_code VARCHAR(10) NOT NULL,
    title VARCHAR(255) NOT NULL,
    retry BOOLEAN NOT NULL,
    requested INT NOT NULL,
    questions LONGTEXT NOT NULL,
    responses LONGTEXT,
    total INT NOT NULL,
    correct_count INT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    submitted_at TIMESTAMP NULL,
    FOREIGN KEY(user_id) REFERENCES app_user(id)
);
CREATE INDEX ix_attempt ON study_attempt(user_id,submitted_at);
CREATE TABLE study_mistake (
    question_id VARCHAR(36) PRIMARY KEY,
    user_id BIGINT NOT NULL,
    course_code VARCHAR(10) NOT NULL,
    title VARCHAR(255) NOT NULL,
    snapshot LONGTEXT NOT NULL,
    mastered BOOLEAN DEFAULT FALSE NOT NULL,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    FOREIGN KEY(user_id) REFERENCES app_user(id)
);
CREATE INDEX ix_mistake ON study_mistake(user_id,mastered);
