package com.callback.backend.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record PhoneVerifyRequest(
        @NotBlank(message = "Podaj numer telefonu")
        String phoneNumber,

        @NotNull(message = "Wpisz kod z SMS-a")
        @Pattern(regexp = "[0-9]{6}", message = "Kod ma 6 cyfr")
        String code
) {
}
