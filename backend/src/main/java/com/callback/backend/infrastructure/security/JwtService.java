package com.callback.backend.infrastructure.security;

import com.callback.backend.infrastructure.persistence.entity.UserEntity;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * Wydaje i weryfikuje tokeny JWT (HMAC-SHA).
 *
 * <p>Sekret nie ma wartości domyślnej: pochodzi ze zmiennej środowiskowej {@code JWT_SECRET}
 * (właściwość {@code application.security.jwt.secret-key}). Gdy go brakuje albo jest za krótki,
 * aplikacja nie wystartuje – lepiej to niż działanie z kluczem znanym z repozytorium.
 */
@Service
public class JwtService {

    /** HS256 wymaga klucza co najmniej 256-bitowego. */
    static final int MIN_SECRET_BYTES = 32;

    private final SecretKey signingKey;
    private final long jwtExpiration;

    public JwtService(
            @Value("${application.security.jwt.secret-key:}") String secretKey,
            @Value("${application.security.jwt.expiration:900000}") long jwtExpiration) {
        this.signingKey = buildKey(secretKey);
        this.jwtExpiration = jwtExpiration;
    }

    static SecretKey buildKey(String secretKey) {
        if (secretKey == null || secretKey.isBlank()) {
            throw new IllegalStateException(
                    "Brak sekretu JWT. Ustaw zmienną środowiskową JWT_SECRET (co najmniej "
                            + MIN_SECRET_BYTES + " bajty).");
        }
        byte[] bytes = secretKey.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "Sekret JWT jest za krótki: " + bytes.length + " B, wymagane co najmniej "
                            + MIN_SECRET_BYTES + " B.");
        }
        return Keys.hmacShaKeyFor(bytes);
    }

    public String generateToken(UserEntity user) {
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .subject(user.getEmail())
                .issuedAt(new Date(now))
                .expiration(new Date(now + jwtExpiration))
                .signWith(signingKey)
                .compact();
    }

    /** Ile sekund ważny jest access token (pole {@code expiresIn} w odpowiedzi). */
    public long expirationSeconds() {
        return jwtExpiration / 1000;
    }

    public String extractEmail(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload()
                .getSubject();
    }

    public boolean isTokenValid(String token) {
        try {
            Jwts.parser().verifyWith(signingKey).build().parseSignedClaims(token);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }
}
