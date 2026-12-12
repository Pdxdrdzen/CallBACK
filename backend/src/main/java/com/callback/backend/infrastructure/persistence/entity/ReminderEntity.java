package com.callback.backend.infrastructure.persistence.entity;

import com.callback.backend.domain.model.PriorityLevel;
import com.callback.backend.domain.model.ReminderStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Jedno przypomnienie na osobę (READAI §8.4): zbiera wszystkie niepotwierdzone zdarzenia CRITICAL/HIGH
 * od tej samej osoby, a poziom jest najwyższym z nich.
 */
@Entity
@Table(name = "reminders")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReminderEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @Column(name = "person_key", nullable = false, length = 100)
    private String personKey;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "contact_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private ContactEntity contact;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PriorityLevel level;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReminderStatus status;

    @Builder.Default
    @Column(name = "message_count", nullable = false)
    private int messageCount = 0;

    @Builder.Default
    @Column(name = "missed_call_count", nullable = false)
    private int missedCallCount = 0;

    @Column(name = "first_event_at", nullable = false)
    private OffsetDateTime firstEventAt;

    @Column(name = "last_event_at", nullable = false)
    private OffsetDateTime lastEventAt;

    @Column(name = "next_reminder_at", nullable = false)
    private OffsetDateTime nextReminderAt;

    @Builder.Default
    @Column(name = "reminders_sent", nullable = false)
    private int remindersSent = 0;

    @Column(name = "last_reminded_at")
    private OffsetDateTime lastRemindedAt;

    @Column(name = "closed_at")
    private OffsetDateTime closedAt;

    @Column(name = "close_reason", length = 30)
    private String closeReason;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Version
    @Column(nullable = false)
    private long version;

    public boolean isOpen() {
        return status == ReminderStatus.OPEN;
    }

    public void close(ReminderStatus newStatus, String reason, OffsetDateTime at) {
        this.status = newStatus;
        this.closeReason = reason;
        this.closedAt = at;
    }
}