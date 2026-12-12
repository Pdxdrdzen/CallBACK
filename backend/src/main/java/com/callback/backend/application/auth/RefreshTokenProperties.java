package com.callback.backend.application.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Czas życia refresh tokenu (P1-8). Access token: {@code application.security.jwt.expiration}.
 *
 * @param ttl czas życia jednego refresh tokenu; każde odświeżenie daje nowy token z pełnym czasem
 */
@ConfigurationProperties(prefix = "application.security.refresh-token")
public record RefreshTokenProperties(Duration ttl) {

    public RefreshTokenProperties {
        if (ttl == null) {
            ttl = Duration.ofDays(30);
        }
    }
}
