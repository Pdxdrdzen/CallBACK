package com.callback.backend.application.dto;

import com.callback.backend.domain.model.EventType;
import com.callback.backend.domain.model.PriorityLevel;
import com.callback.backend.infrastructure.persistence.entity.IncomingMessageEntity;

import java.util.UUID;

/**
 * Odpowiedź na zgłoszenie zdarzenia. {@code status}:
 * <ul>
 *   <li>PROCESSED – nowe zdarzenie;</li>
 *   <li>DUPLICATE – ponowna wysyłka tego samego eventId (wynik jak za pierwszym razem);</li>
 *   <li>MERGED – to samo nieodebrane połączenie co wcześniejsze zdarzenie (SMS operatora, P1-14):
 *       priorytet i punkty są tamtego zdarzenia, a {@code mergedIntoEventId} wskazuje je.</li>
 * </ul>
 * {@code missedCallNotice} = SMS rozpoznany jako powiadomienie operatora o nieodebranym połączeniu.
 * Odebrane i wychodzące połączenia nie mają priorytetu ani punktów.
 */
public record IngestionResult(
        UUID eventId,
        String status,
        EventType type,
        PriorityLevel priority,
        Integer score,
        boolean missedCallNotice,
        UUID mergedIntoEventId
) {
    public static final String MERGED = "MERGED";

    /**
     * @param mergedInto zdarzenie, do którego dołączono {@code message}, albo null
     */
    public static IngestionResult of(IncomingMessageEntity message, String status, IncomingMessageEntity mergedInto) {
        if (mergedInto == null) {
            return new IngestionResult(message.getEventId(), status, message.getEventType(),
                    message.getCalculatedPriority(), message.getPriorityScore(), message.isMissedCallNotice(), null);
        }
        String finalStatus = "PROCESSED".equals(status) ? MERGED : status;
        return new IngestionResult(message.getEventId(), finalStatus, message.getEventType(),
                mergedInto.getCalculatedPriority(), mergedInto.getPriorityScore(), message.isMissedCallNotice(),
                mergedInto.getEventId());
    }

    public static IngestionResult of(IncomingMessageEntity message, String status) {
        return of(message, status, null);
    }
}