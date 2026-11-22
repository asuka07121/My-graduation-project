package com.learningqa;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import com.learningqa.document.LearningDocumentMapper;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
class DatabaseConnectionTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldConnectToLearningQaDatabase() {
        String database = jdbcTemplate.queryForObject(
                "SELECT DATABASE()", String.class
        );

        assertEquals("learning_qa", database);
    }
    @Autowired
    private LearningDocumentMapper documentMapper;

    @Test
    void shouldQueryDocumentTable() {
        Long count = documentMapper.selectCount(null);

        assertNotNull(count);
        assertTrue(count >= 0);

        System.out.println("资料总数：" + count);
    }
}
