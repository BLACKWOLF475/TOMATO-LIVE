package com.tomato.live.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Component
public class JwtTokens {
    private final SecretKey key;

    public JwtTokens(@Value("${tomato.jwt-secret}") String secret) {
        if (secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT_SECRET must contain at least 32 bytes");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public String issue(UUID userId, String role) {
        Instant now = Instant.now();
        return Jwts.builder().subject(userId.toString()).claim("role", role)
                .issuedAt(Date.from(now)).expiration(Date.from(now.plusSeconds(86_400)))
                .signWith(key).compact();
    }

    public Identity verify(String token) {
        var claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
        return new Identity(UUID.fromString(claims.getSubject()), claims.get("role", String.class));
    }

    public record Identity(UUID userId, String role) { }
}
