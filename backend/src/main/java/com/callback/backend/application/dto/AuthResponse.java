package com.callback.backend.application.dto;

/**
 * Para tokenów po rejestracji, logowaniu i odświeżeniu (P1-8).
 *
 * @param accessToken      JWT do nagłówka {@code Authorization: Bearer …}, krótki (domyślnie 15 min)
 * @param refreshToken     jednorazowy token do {@code POST /api/v1/auth/refresh}; po użyciu przestaje działać
 * @param expiresIn        ile sekund ważny jest access token
 * @param refreshExpiresIn ile sekund ważny jest refresh token
 */
public record AuthResponse(
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresIn,
        long refreshExpiresIn
) {
}
