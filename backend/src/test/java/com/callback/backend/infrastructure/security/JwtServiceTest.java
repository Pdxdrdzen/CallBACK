package com.callback.backend.infrastructure.security;

import com.callback.backend.infrastructure.persistence.entity.UserEntity;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.Test;

import java.util.Date;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtServiceTest {

    private static final String SECRET_A = "test-secret-A-0123456789-0123456789-abcdef";
    private static final String SECRET_B = "test-secret-B-0123456789-0123456789-abcdef";
    private static final long ONE_HOUR = 3_600_000L;

    private static UserEntity user(String email) {
        UserEntity user = new UserEntity();
        user.setId(UUID.randomUUID());
        user.setEmail(email);
        return user;
    }

    @Test
    void missingSecretPreventsStartup() {
        assertThrows(IllegalStateException.class, () -> new JwtService("", ONE_HOUR));
        assertThrows(IllegalStateException.class, () -> new JwtService("   ", ONE_HOUR));
        assertThrows(IllegalStateException.class, () -> new JwtService(null, ONE_HOUR));
    }

    @Test
    void tooShortSecretPreventsStartup() {
        assertThrows(IllegalStateException.class, () -> new JwtService("za-krotki-sekret", ONE_HOUR));
    }

    @Test
    void secretLengthIsCountedInUtf8Bytes() {
        // 16 znaków "ż" = 32 bajty w UTF-8, więc wystarczy, choć znaków jest mniej niż 32
        new JwtService("ż".repeat(16), ONE_HOUR);
    }

    @Test
    void generatedTokenIsValidAndCarriesUserIdAndEmail() {
        JwtService service = new JwtService(SECRET_A, ONE_HOUR);
        UserEntity user = user("babcia@example.com");
        String token = service.generateToken(user);

        assertTrue(service.isTokenValid(token));
        JwtService.TokenClaims claims = service.parse(token).orElseThrow();
        assertEquals(user.getId(), claims.userId());
        assertEquals("babcia@example.com", claims.email());
    }

    @Test
    void legacyTokenWithEmailSubjectIsRejected() {
        // Token sprzed P2-3: subject = e-mail, poprawnie podpisany i ważny.
        String legacy = Jwts.builder().subject("babcia@example.com")
                .expiration(new Date(System.currentTimeMillis() + ONE_HOUR))
                .signWith(JwtService.buildKey(SECRET_A)).compact();

        assertTrue(new JwtService(SECRET_A, ONE_HOUR).parse(legacy).isEmpty());
    }

    @Test
    void tokenSignedWithDifferentSecretIsRejected() {
        String foreignToken = new JwtService(SECRET_B, ONE_HOUR).generateToken(user("a@example.com"));

        assertFalse(new JwtService(SECRET_A, ONE_HOUR).isTokenValid(foreignToken));
    }

    @Test
    void expiredTokenIsRejected() {
        JwtService service = new JwtService(SECRET_A, -1_000L);
        String token = service.generateToken(user("a@example.com"));

        assertFalse(service.isTokenValid(token));
    }

    @Test
    void garbageTokenIsRejected() {
        JwtService service = new JwtService(SECRET_A, ONE_HOUR);

        assertFalse(service.isTokenValid("to.nie.jest-token"));
        assertFalse(service.isTokenValid(""));
    }
}
