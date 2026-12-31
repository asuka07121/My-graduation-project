package com.learningqa.service;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class TokenRevocations implements OAuth2TokenValidator<Jwt> {
    // 签名密钥只在本次启动期间有效，因此只需在内存中保留未到期的退出记录。
    private final ConcurrentHashMap<String, Instant> revoked = new ConcurrentHashMap<>();

    // 只在本次进程内签发令牌。使用序号区分同一秒内的改密和重新登录。
    private final AtomicLong generation = new AtomicLong();
    private final ConcurrentHashMap<String, Long> requiredGeneration = new ConcurrentHashMap<>();

    long generation() {
        return generation.get();
    }

    void revokeAll(long userId) {
        requiredGeneration.merge(Long.toString(userId), generation.incrementAndGet(), Math::max);
    }

    public void revoke(Jwt token) {
        Instant now = Instant.now();
        revoked.values().removeIf(expiry -> !expiry.isAfter(now));
        revoked.put(token.getId(), token.getExpiresAt());
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt token) {
        if (token.getId() == null || token.getExpiresAt() == null || token.getSubject() == null
                || revoked.containsKey(token.getId()) || predatesPasswordChange(token)) {
            return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
        }
        return OAuth2TokenValidatorResult.success();
    }

    private boolean predatesPasswordChange(Jwt token) {
        long required = requiredGeneration.getOrDefault(token.getSubject(), 0L);
        Object issued = token.getClaim("generation");
        return required > 0 && (!(issued instanceof Number sequence) || sequence.longValue() < required);
    }
}
