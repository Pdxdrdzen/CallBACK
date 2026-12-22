package com.callback.backend.application.dto;

import jakarta.validation.constraints.NotBlank;

public record PhoneCodeRequest(
        @NotBlank(message = "Podaj numer telefonu")
        String phoneNumber
) {
}
