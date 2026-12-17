package com.hiretrack.security;

import org.springframework.security.oauth2.jwt.Jwt;

public final class JwtUserId {
    private JwtUserId() {
    }

    public static Long fromVerifiedToken(Jwt jwt) {
        Number rawId = jwt.getClaim("uid");
        Long id = rawId == null ? null : rawId.longValue();
        if (id == null || id <= 0) {
            throw new IllegalStateException("The verified token is missing its user identity.");
        }
        return id;
    }
}
