package com.learningqa;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;

import java.time.Instant;

public final class TestTokens {
    private TestTokens() {}

    public static String bearer(JwtEncoder encoder, long expiresInSeconds) {
        return bearer(encoder, expiresInSeconds, 7L);
    }

    public static String bearer(JwtEncoder encoder, long expiresInSeconds, long userId) {
        Instant now = Instant.now();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        var claims = JwtClaimsSet.builder().subject(Long.toString(userId)).id("test-session-" + userId)
                .claim("role","STUDENT").claim("version",0)
                .issuedAt(now.minusSeconds(120))
                .expiresAt(now.plusSeconds(expiresInSeconds)).build();
        return "Bearer " + encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
