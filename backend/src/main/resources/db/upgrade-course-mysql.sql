-- MySQL 8 only. Execute once after study.sql, including on new installations.
-- Keep old document codes. The FK and course catalog replace the four-value CHECK.
ALTER TABLE study_course MODIFY code VARCHAR(10) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL;
SET @drop_old_check = IF(EXISTS(
    SELECT 1 FROM information_schema.TABLE_CONSTRAINTS
    WHERE CONSTRAINT_SCHEMA=DATABASE() AND TABLE_NAME='learning_document'
      AND CONSTRAINT_TYPE='CHECK' AND CONSTRAINT_NAME='chk_document_course'
), 'DROP CHECK chk_document_course, ', '');
SET @migrate_courses = CONCAT('ALTER TABLE learning_document ', @drop_old_check,
    'MODIFY course_code VARCHAR(10) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL, ',
    'ADD CONSTRAINT fk_study_course FOREIGN KEY (course_code) REFERENCES study_course(code)');
PREPARE migrate_courses FROM @migrate_courses;
EXECUTE migrate_courses;
DEALLOCATE PREPARE migrate_courses;
