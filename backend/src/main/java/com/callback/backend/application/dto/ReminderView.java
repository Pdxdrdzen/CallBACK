package com.callback.backend.application.dto;

import com.callback.backend.domain.model.PriorityLevel;
import com.callback.backend.domain.model.ReminderStatus;
import com.callback.backend.infrastructure.persistence.entity.ReminderEntity;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Przypomnienie dla aplikacji. {@code contactName} = null, gdy nadawca nie jest (już) kontaktem;
 * wtedy aplikacja pokazuje {@code sender}. Treści SMS-ów tu nie ma – są w historii zdarzeń.
 */
public record ReminderView(
        UUID id,
        ReminderStatus status,
        PriorityLevel level,
        String contactName,
        String sender,
        int messageCount,
        int missedCallCount,
        OffsetDateTime firstEventAt,
        OffsetDateTime lastEventAt,
        int remindersSent,
        OffsetDateTime nextReminderAt,
        OffsetDateTime closedAt,
        String closeReason
) {
    public static ReminderView of(ReminderEntity reminder) {
        return new ReminderView(
                reminder.getId(),
                reminder.getStatus(),
                reminder.getLevel(),
                reminder.getContact() == null ? null : reminder.getContact().getName(),
                reminder.getPersonKey(),
                reminder.getMessageCount(),
                reminder.getMissedCallCount(),
                reminder.getFirstEventAt(),
                reminder.getLastEventAt(),
                reminder.getRemindersSent(),
                reminder.isOpen() ? reminder.getNextReminderAt() : null,
                reminder.getClosedAt(),
                reminder.getCloseReason());
    }
}