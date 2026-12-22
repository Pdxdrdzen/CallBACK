package com.callback.backend.application.dto;

/**
 * Profil zalogowanego użytkownika. {@code phoneNumber} może być {@code null} dla kont
 * założonych przed migracją V4.
 *
 * @param keywordsFromUnknownNumbers czy słowa kluczowe działają dla numerów spoza kontaktów (domyślnie nie)
 */
public record UserProfileResponse(
        String email,
        String firstName,
        String phoneNumber,
        boolean keywordsFromUnknownNumbers
) {}