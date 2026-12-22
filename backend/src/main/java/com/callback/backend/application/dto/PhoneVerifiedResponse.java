package com.callback.backend.application.dto;

/** Jednorazowe potwierdzenie numeru, wymagane przy rejestracji. */
public record PhoneVerifiedResponse(String verificationToken, long expiresIn) {
}
