package com.callback.backend.application.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Ustawienia klasyfikacji zalogowanego użytkownika.
 *
 * @param keywordsFromUnknownNumbers czy słowa kluczowe mają działać dla numerów spoza kontaktów (READAI §7.2)
 */
public record UpdateSettingsRequest(
        @NotNull(message = "Podaj, czy słowa kluczowe mają działać dla nieznanych numerów")
        Boolean keywordsFromUnknownNumbers
) {}