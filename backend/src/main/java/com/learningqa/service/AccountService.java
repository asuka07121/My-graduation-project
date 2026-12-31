package com.learningqa.service;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.util.LinkedHashMap;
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

    private final TokenRevocations revocations;
    private final SecureRandom random = new SecureRandom();

    public AccountService(JdbcTemplate jdbc, PasswordEncoder passwords, JwtEncoder encoder,
                          TokenRevocations revocations) {
        this.revocations = revocations;
        this.jdbc = jdbc;
        this.passwords = passwords;
        this.encoder = encoder;
        this.dummyHash = passwords.encode("unused");
    }

    public record User(long id, String username, String role) {
        public User(long id, String username) { this(id, username, "STUDENT"); }
    }
    public record Login(User user, String token, Instant expiresAt) {}
    private record Account(User user, String passwordHash, boolean enabled, long version) {}

    public record Registration(long id, String username, String recoveryCode) {
        @Override public String toString() { return "Registration[redacted]"; }
    }

    public Registration register(String username, String password, boolean withRecoveryCode) {
        String name = normalize(username, password);
        requireNewPassword(password);
        String code = withRecoveryCode ? generateCode() : null;
        String hash = passwords.encode(password);
        try {
            jdbc.update("INSERT INTO app_user (username, password_hash, recovery_hash) VALUES (?, ?, ?)",
                    name, hash, code == null ? null : passwords.encode(code));
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "用户名已被使用");
        }
        return jdbc.queryForObject("SELECT id, username FROM app_user WHERE username = ?",
                (rs, i) -> new Registration(rs.getLong("id"), rs.getString("username"), code), name);
    }

    public Login login(String username, String password) {
        String name = normalize(username, password);
        // 必须在读取凭据之前取序号，避免并发改密后旧密码换到有效令牌。
        long generation = revocations.generation();
        var accounts = jdbc.query("SELECT id, username, password_hash, role_code, enabled, auth_version FROM app_user WHERE username = ?",
                (rs, i) -> new Account(new User(rs.getLong("id"), rs.getString("username"), rs.getString("role_code")),
                        rs.getString("password_hash"), rs.getBoolean("enabled"), rs.getLong("auth_version")), name);
        Account account = accounts.isEmpty() ? null : accounts.get(0);
        // 用户不存在时也做一次密码校验，两个失败分支给出相同提示。
        boolean matches = passwords.matches(password, account == null ? dummyHash : account.passwordHash());
        if (account == null || !matches) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "用户名或密码错误");
        }

        if (!account.enabled()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "账号已停用，请联系管理员");
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        Instant expiresAt = now.plus(2, ChronoUnit.HOURS);
        var claims = JwtClaimsSet.builder().subject(Long.toString(account.user().id()))
                .claim("generation", generation).claim("role", account.user().role()).claim("version", account.version())
                .id(UUID.randomUUID().toString()).issuedAt(now).expiresAt(expiresAt).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new Login(account.user(), token, expiresAt);
    }

    public User currentUser(long id) {
        return jdbc.query("SELECT id, username, role_code FROM app_user WHERE enabled=TRUE AND id = ?",
                        (rs, i) -> new User(rs.getLong("id"), rs.getString("username"), rs.getString("role_code")), id)
                .stream().findFirst().orElseThrow(() ->
                        new ResponseStatusException(HttpStatus.UNAUTHORIZED, "请重新登录"));
    }

    // 32 种符号，每组 4 位，避开 0、1、I、O。
    private static final String ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
    private String generateCode() {
        StringBuilder code = new StringBuilder(19);
        for (int i = 0; i < 16; i++) {
            if (i > 0 && i % 4 == 0) code.append('-');
            code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }

    // 单实例内限制恢复码验证频率，不影响正常登录。未知账号使用相同规则。
    private record Attempts(long until, int count) {}
    private final LinkedHashMap<String, Attempts> recoveryAttempts = new LinkedHashMap<>();
    private synchronized void checkAttempts(String name) {
        long now = System.currentTimeMillis();
        var entry = recoveryAttempts.get(name);
        if (entry == null || entry.until() <= now) {
            if (recoveryAttempts.size() >= 4096)
                recoveryAttempts.remove(recoveryAttempts.keySet().iterator().next());
            entry = new Attempts(now + 60_000, 0);
        }
        if (entry.count() >= 5)
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "尝试次数过多，请一分钟后再试");
        recoveryAttempts.put(name, new Attempts(entry.until(), entry.count() + 1));
    }

    private String normalizeCode(String code) {
        if (code == null || code.length() > 80) throw invalidCode();
        String digits = code.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
        if (digits.matches("[" + ALPHABET + "]{16}"))
            return digits.replaceAll("(.{4})(?=.)", "$1-");
        // 兼容已发放的旧码，下一次重置自动轮换。
        if (digits.matches("[0-9A-F]{32}"))
            return digits.replaceAll("(.{8})(?=.)", "$1-");
        throw invalidCode();
    }

    private void requireNewPassword(String password) {
        if (password == null || password.isBlank() || password.length() < 8 || password.length() > 128) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请设置 8 至 128 个字符的非空密码");
        }
    }

    // 已登录也必须核验当前密码，不能只依赖持有的 JWT。
    private String verifyCurrent(long id, String current) {
        String hash = jdbc.queryForObject("SELECT password_hash FROM app_user WHERE id = ?", String.class, id);
        if (current == null || current.length() > 128 || !passwords.matches(current, hash)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "当前密码不正确");
        }
        return hash;
    }

    public String issueRecoveryCode(long id, String current) {
        String hash = verifyCurrent(id, current);
        String code = generateCode();
        int changed = jdbc.update("UPDATE app_user SET recovery_hash = ? WHERE id = ? AND password_hash = ?",
                passwords.encode(code), id, hash);
        if (changed != 1) throw new ResponseStatusException(HttpStatus.CONFLICT, "密码已变更，请重新登录");
        return code;
    }

    public String changePassword(long id, String current, String replacement) {
        requireNewPassword(replacement);
        String hash = verifyCurrent(id, current);
        if (current.equals(replacement)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "新密码不能与当前密码相同");
        }
        return replacePassword(id, replacement, hash, null);
    }

    public String resetPassword(String username, String code, String replacement) {
        requireNewPassword(replacement);
        String name = normalize(username, replacement);
        checkAttempts(name);
        String normalized = normalizeCode(code);
        record Recovery(long id, String hash) {}
        var account = jdbc.query("SELECT id, recovery_hash FROM app_user WHERE username = ?",
                (rs, i) -> new Recovery(rs.getLong("id"), rs.getString("recovery_hash")), name)
                .stream().findFirst().orElse(null);
        String stored = account == null ? null : account.hash();
        boolean verified = passwords.matches(normalized, stored == null ? dummyHash : stored);
        if (stored == null || !verified) throw invalidCode();
        String nextCode = replacePassword(account.id(), replacement, null, stored);
        synchronized (this) { recoveryAttempts.remove(name); }
        return nextCode;
    }

    private ResponseStatusException invalidCode() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "用户名或恢复码不正确，或恢复码已失效");
    }

    // 在同一条更新中核对旧凭据、更新密码并轮换恢复码，两个并发请求最多成功一次。
    private String replacePassword(long id, String replacement, String oldPasswordHash, String oldCodeHash) {
        String code = generateCode();
        String sql = "UPDATE app_user SET password_hash = ?, recovery_hash = ? WHERE id = ? AND ";
        int changed = jdbc.update(sql + (oldCodeHash == null ? "password_hash = ?" : "recovery_hash = ?"),
                passwords.encode(replacement), passwords.encode(code), id,
                oldCodeHash == null ? oldPasswordHash : oldCodeHash);
        if (changed != 1) {
            if (oldCodeHash != null) throw invalidCode();
            throw new ResponseStatusException(HttpStatus.CONFLICT, "密码已变更，请重新登录");
        }
        revocations.revokeAll(id);
        return code;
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
