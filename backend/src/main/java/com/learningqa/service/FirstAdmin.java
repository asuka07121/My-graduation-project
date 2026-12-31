package com.learningqa.service;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name="study.bootstrap", havingValue="true")
public class FirstAdmin implements ApplicationRunner {
    private final JdbcTemplate jdbc;
    private final AccountService accounts;
    FirstAdmin(JdbcTemplate jdbc, AccountService accounts) {
        this.jdbc = jdbc;
        this.accounts = accounts;
    }

    @Override @Transactional
    public void run(ApplicationArguments args) {
        if (jdbc.queryForObject("SELECT COUNT(*) FROM app_user WHERE role_code='ADMIN'", Integer.class)>0) return;
        var account = accounts.register(System.getenv("STUDY_ADMIN_NAME"), System.getenv("STUDY_ADMIN_PASSWORD"), false);
        jdbc.update("UPDATE app_user SET role_code='ADMIN', auth_version=1 WHERE id=?", account.id());
    }
}
