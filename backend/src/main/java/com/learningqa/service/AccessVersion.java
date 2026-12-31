package com.learningqa.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

@Component
public class AccessVersion implements OAuth2TokenValidator<Jwt> {
    private final JdbcTemplate jdbc;
    public AccessVersion(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override public OAuth2TokenValidatorResult validate(Jwt jwt) {
        if (jwt.getSubject() != null && jwt.getClaim("version") instanceof Number version
                && jdbc.queryForObject("""
                    SELECT COUNT(*) FROM app_user WHERE id=? AND enabled=TRUE
                    AND auth_version=? AND role_code=?
                    """, Integer.class, Long.parseLong(jwt.getSubject()), version.longValue(),
                    jwt.getClaimAsString("role")) == 1) {
            return OAuth2TokenValidatorResult.success();
        }
        return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
    }
}
