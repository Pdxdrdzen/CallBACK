package com.callback.backend.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RefreshTokenRequest(
        @NotBlank(message = "Refresh token jest wymagany")
        @Size(max = 200, message = "Niepoprawny refresh token")
        String refreshToken
) {
}
