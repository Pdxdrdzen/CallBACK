package com.callback.backend.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Token FCM z aplikacji (P1-5). */
public record DeviceTokenRequest(
        @NotBlank(message = "Podaj token urządzenia")
        @Size(max = 4096, message = "Token urządzenia jest za długi")
        String token
) {
}