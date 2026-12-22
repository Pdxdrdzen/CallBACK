package com.callback.backend.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Pominięte imię ({@code null}) zostaje bez zmian, puste je usuwa. */
public record UpdateProfileRequest(
        @Size(max = 50, message = "Imię może mieć najwyżej 50 znaków")
        String firstName,

        @NotBlank(message = "Numer telefonu jest wymagany")
        @Pattern(regexp = "^\\+?[0-9\\s\\-]{7,15}$", message = "Wprowadź poprawny numer telefonu")
        String phoneNumber
) {}