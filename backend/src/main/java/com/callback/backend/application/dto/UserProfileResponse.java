package com.callback.backend.application.dto;

/**
 * Profil zalogowanego użytkownika. {@code phoneNumber} może być {@code null} dla kont
 * założonych przed migracją V4.
 */
public record UserProfileResponse(
        String email,
        String phoneNumber
) {}