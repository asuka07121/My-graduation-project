package com.learningqa.service;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class TokenRevocations implements OAuth2TokenValidator<Jwt> {
    // 签名密钥只在本次启动期间有效，因此只需在内存中保留未到期的退出记录。
    private final ConcurrentHashMap<String, Instant> revoked = new ConcurrentHashMap<>();

    public void revoke(Jwt token) {
        Instant now = Instant.now();
        revoked.values().removeIf(expiry -> !expiry.isAfter(now));
        revoked.put(token.getId(), token.getExpiresAt());
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt token) {
        if (token.getId() == null || token.getExpiresAt() == null || token.getSubject() == null
                || revoked.containsKey(token.getId())) {
            return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
        }
        return OAuth2TokenValidatorResult.success();
    }
}
