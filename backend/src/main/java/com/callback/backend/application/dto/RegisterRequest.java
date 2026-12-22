package com.callback.backend.application.dto;

import com.callback.backend.common.security.PasswordPolicy;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Numer telefonu nie jest tu podawany: serwer bierze go z potwierdzenia ({@code verificationToken}). */
public record RegisterRequest(
        @NotBlank(message = "Email jest wymagany")
        @Email(message = "Niepoprawny format adresu email. Spróbuj ponownie")
        String email,

        @NotNull(message = PasswordPolicy.MESSAGE)
        @Pattern(regexp = PasswordPolicy.REGEX, message = PasswordPolicy.MESSAGE)
        String password,

        @NotBlank(message = "Najpierw potwierdź numer telefonu")
        String verificationToken
) {}
