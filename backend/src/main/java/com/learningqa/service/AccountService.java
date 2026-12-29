package com.learningqa.service;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.UUID;

@Service
public class AccountService {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwords;
    private final JwtEncoder encoder;
    private final String dummyHash;

    public AccountService(JdbcTemplate jdbc, PasswordEncoder passwords, JwtEncoder encoder) {
        this.jdbc = jdbc;
        this.passwords = passwords;
        this.encoder = encoder;
        this.dummyHash = passwords.encode("unused");
    }

    public record User(long id, String username) {}
    public record Login(User user, String token, Instant expiresAt) {}
    private record Account(User user, String passwordHash) {}

    public User register(String username, String password) {
        String name = normalize(username, password);
        if (password.length() < 8) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "密码至少需要 8 个字符");
        }
        String hash = passwords.encode(password);
        try {
            jdbc.update("INSERT INTO app_user (username, password_hash) VALUES (?, ?)", name, hash);
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "用户名已被使用");
        }
        return jdbc.queryForObject("SELECT id, username FROM app_user WHERE username = ?",
                (rs, i) -> new User(rs.getLong("id"), rs.getString("username")), name);
    }

    public Login login(String username, String password) {
        String name = normalize(username, password);
        var accounts = jdbc.query("SELECT id, username, password_hash FROM app_user WHERE username = ?",
                (rs, i) -> new Account(new User(rs.getLong("id"), rs.getString("username")),
                        rs.getString("password_hash")), name);
        Account account = accounts.isEmpty() ? null : accounts.get(0);
        // 用户不存在时也做一次密码校验，两个失败分支给出相同提示。
        boolean matches = passwords.matches(password, account == null ? dummyHash : account.passwordHash());
        if (account == null || !matches) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "用户名或密码错误");
        }

        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        Instant expiresAt = now.plus(2, ChronoUnit.HOURS);
        var claims = JwtClaimsSet.builder().subject(Long.toString(account.user().id()))
                .id(UUID.randomUUID().toString()).issuedAt(now).expiresAt(expiresAt).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new Login(account.user(), token, expiresAt);
    }

    public User currentUser(long id) {
        return jdbc.query("SELECT id, username FROM app_user WHERE id = ?",
                        (rs, i) -> new User(rs.getLong("id"), rs.getString("username")), id)
                .stream().findFirst().orElseThrow(() ->
                        new ResponseStatusException(HttpStatus.UNAUTHORIZED, "请重新登录"));
    }

    private String normalize(String username, String password) {
        String name = username == null ? "" : username.strip().toLowerCase(Locale.ROOT);
        if (!name.matches("[a-z0-9_]{3,32}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "用户名需要 3 到 32 位英文字母、数字或下划线");
        }
        if (password == null || password.isBlank() || password.length() > 128) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "密码不能为空或超过 128 个字符");
        }
        return name;
    }
}
