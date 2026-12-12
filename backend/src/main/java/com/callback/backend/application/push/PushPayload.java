package com.callback.backend.application.push;

import com.callback.backend.domain.model.EventType;
import com.callback.backend.domain.model.PriorityLevel;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Treść wiadomości w kolejce i pusha (P1-4). Jeden typ dla obu rodzajów pusha, budowany przez ObjectMapper,
 * a nie sklejany z napisów.
 *
 * <p>Prywatność (READAI §10): <b>bez nadawcy i treści SMS-a</b>. Push niesie tylko identyfikatory i poziom;
 * aplikacja pobiera szczegóły z serwera po uwierzytelnieniu. Dzięki temu treść nie trafia do Google (FCM),
 * do brokera ani do logów.
 *
 * @param kind             EVENT – nowe zdarzenie, REMINDER – przypomnienie
 * @param recipientUserId  odbiorca (z tokena przy przyjęciu zdarzenia)
 * @param priority         poziom; od niego zależy kolejka i kanał powiadomienia
 * @param messageId        EVENT: id zapisanego zdarzenia
 * @param eventType        EVENT: typ zdarzenia (SMS operatora jako MISSED_CALL)
 * @param reminderId       REMINDER: id przypomnienia
 * @param messageCount     REMINDER: ile wiadomości zebrało przypomnienie
 * @param missedCallCount  REMINDER: ile nieodebranych połączeń
 * @param firstEventAt     REMINDER: od kiedy („dzwoniła 35 minut temu”)
 * @param reminderNumber   REMINDER: które to przypomnienie z kolei
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PushPayload(
        Kind kind,
        UUID recipientUserId,
        PriorityLevel priority,
        UUID messageId,
        EventType eventType,
        UUID reminderId,
        Integer messageCount,
        Integer missedCallCount,
        OffsetDateTime firstEventAt,
        Integer reminderNumber
) {
    public enum Kind { EVENT, REMINDER }

    public static PushPayload event(UUID recipientUserId, PriorityLevel priority, UUID messageId, EventType eventType) {
        return new PushPayload(Kind.EVENT, recipientUserId, priority, messageId, eventType,
                null, null, null, null, null);
    }

    public static PushPayload reminder(UUID recipientUserId, PriorityLevel priority, UUID reminderId,
                                       int messageCount, int missedCallCount, OffsetDateTime firstEventAt,
                                       int reminderNumber) {
        return new PushPayload(Kind.REMINDER, recipientUserId, priority, null, null,
                reminderId, messageCount, missedCallCount, firstEventAt, reminderNumber);
    }

    /** Opis do logów: same identyfikatory, bez danych osobowych (P2-7). */
    public String toLogString() {
        return kind == Kind.EVENT
                ? "EVENT messageId=%s userId=%s priority=%s type=%s".formatted(messageId, recipientUserId, priority, eventType)
                : "REMINDER reminderId=%s userId=%s priority=%s nr=%s".formatted(reminderId, recipientUserId, priority, reminderNumber);
    }
}