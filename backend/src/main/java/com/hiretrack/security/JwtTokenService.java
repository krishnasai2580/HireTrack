package com.hiretrack.security;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import com.hiretrack.entity.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.stereotype.Service;

@Service
public class JwtTokenService {
    private final JwtEncoder encoder;
    private final long expirationMs;

    public JwtTokenService(JwtEncoder encoder, @Value("${app.jwt.expiration-ms:900000}") long expirationMs) {
        if (expirationMs < 60_000 || expirationMs > 86_400_000) {
            throw new IllegalArgumentException("JWT_EXPIRATION_MS must be between 60000 and 86400000 milliseconds.");
        }
        this.encoder = encoder;
        this.expirationMs = expirationMs;
    }

    public String createAccessToken(User user) {
        Instant issuedAt = Instant.now();
        Instant expiresAt = issuedAt.plus(expirationMs, ChronoUnit.MILLIS);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("hiretrack")
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .subject(user.getEmail())
                .claim("uid", user.getId())
                .claim("email", user.getEmail())
                .claim("role", user.getRole().name())
                .claim("auth_version", user.getAuthVersion())
                .claim("password_change_only", user.mustChangePassword())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    public long getExpirationSeconds() {
        return expirationMs / 1000;
    }
}
