package com.callback.backend.application.dto;

import com.callback.backend.domain.model.EventType;
import com.callback.backend.domain.model.PriorityLevel;
import com.callback.backend.infrastructure.persistence.entity.IncomingMessageEntity;

import java.util.UUID;

/**
 * Odpowiedź na zgłoszenie zdarzenia. {@code status} = PROCESSED dla nowego zdarzenia,
 * DUPLICATE dla ponownej wysyłki tego samego eventId (wtedy wynik jest ten sam co za pierwszym razem).
 * Odebrane i wychodzące połączenia nie mają priorytetu ani punktów.
 */
public record IngestionResult(
        UUID eventId,
        String status,
        EventType type,
        PriorityLevel priority,
        Integer score
) {
    public static IngestionResult of(IncomingMessageEntity message, String status) {
        return new IngestionResult(message.getEventId(), status, message.getEventType(),
                message.getCalculatedPriority(), message.getPriorityScore());
    }
}