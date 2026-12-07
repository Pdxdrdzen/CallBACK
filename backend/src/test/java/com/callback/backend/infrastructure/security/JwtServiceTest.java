package com.callback.backend.infrastructure.security;

import com.callback.backend.infrastructure.persistence.entity.UserEntity;
import org.junit.jupiter.api.Test;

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
    void generatedTokenIsValidAndCarriesEmail() {
        JwtService service = new JwtService(SECRET_A, ONE_HOUR);
        String token = service.generateToken(user("babcia@example.com"));

        assertTrue(service.isTokenValid(token));
        assertEquals("babcia@example.com", service.extractEmail(token));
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
