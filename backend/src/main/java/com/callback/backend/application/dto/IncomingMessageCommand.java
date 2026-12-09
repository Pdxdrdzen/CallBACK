package com.callback.backend.application.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Zdarzenie przesłane przez aplikację mobilną. Odbiorcy nie ma w treści żądania:
 * jest nim zawsze właściciel tokena (P0-3), więc nie da się wstrzyknąć wiadomości innemu użytkownikowi.
 */
public record IncomingMessageCommand(
        @NotBlank(message = "Identyfikator nadawcy nie może być pusty")
        String senderIdentifier,

        @NotBlank(message = "Treść wiadomości nie może być pusta")
        String rawContent
) {}