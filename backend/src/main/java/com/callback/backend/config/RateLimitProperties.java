package com.callback.backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Limity prób (P2-1, READAI §10). Każdy limit to kubełek tokenów: {@code capacity} żądań,
 * odnawianych równomiernie w ciągu {@code period}.
 *
 * @param login    logowanie, na adres IP
 * @param register rejestracja, na adres IP
 * @param phoneCode   wysłanie kodu SMS, na adres IP (limit na numer ma PhoneVerificationProperties)
 * @param phoneVerify sprawdzenie kodu SMS, na adres IP
 * @param refresh  odświeżenie tokenu, na adres IP
 * @param events   przyjmowanie zdarzeń z telefonu, na użytkownika
 */
@ConfigurationProperties(prefix = "callback.rate-limit")
public record RateLimitProperties(Boolean enabled, Limit login, Limit register, Limit phoneCode, Limit phoneVerify,
                                  Limit refresh, Limit events) {

    public record Limit(int capacity, Duration period) {
    }

    public RateLimitProperties {
        enabled = enabled == null || enabled;
        login = login != null ? login : new Limit(10, Duration.ofMinutes(1));
        register = register != null ? register : new Limit(10, Duration.ofHours(1));
        phoneCode = phoneCode != null ? phoneCode : new Limit(10, Duration.ofHours(1));
        phoneVerify = phoneVerify != null ? phoneVerify : new Limit(30, Duration.ofHours(1));
        refresh = refresh != null ? refresh : new Limit(30, Duration.ofMinutes(1));
        events = events != null ? events : new Limit(120, Duration.ofMinutes(1));
    }
}
