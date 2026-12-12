package com.callback.backend.application.dto;

import com.callback.backend.domain.model.EventType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Zdarzenie z telefonu (READAI §6). Odbiorcy nie ma w treści żądania – jest nim właściciel tokena (P0-3).
 *
 * @param eventId    UUID nadany na telefonie; ponowna wysyłka z tym samym id nie tworzy duplikatu
 * @param type       SMS, MISSED_CALL, ANSWERED_CALL albo OUTGOING_CALL
 * @param sender     numer nadawcy w dowolnym zapisie; pusty = numer zastrzeżony (traktowany jak nieznany)
 * @param content    treść SMS-a; dla połączeń pomijana
 * @param occurredAt czas zdarzenia na telefonie
 */
public record IncomingEventCommand(
        @NotNull(message = "Identyfikator zdarzenia jest wymagany")
        UUID eventId,

        @NotNull(message = "Typ zdarzenia jest wymagany")
        EventType type,

        @Size(max = 100, message = "Identyfikator nadawcy może mieć najwyżej 100 znaków")
        String sender,

        String content,

        @NotNull(message = "Czas zdarzenia jest wymagany")
        OffsetDateTime occurredAt
) {}