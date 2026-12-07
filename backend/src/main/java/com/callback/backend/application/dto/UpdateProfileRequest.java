package com.callback.backend.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record UpdateProfileRequest(
        @NotBlank(message = "Numer telefonu jest wymagany")
        @Pattern(regexp = "^\\+?[0-9\\s\\-]{7,15}$", message = "Wprowadź poprawny numer telefonu")
        String phoneNumber
) {}