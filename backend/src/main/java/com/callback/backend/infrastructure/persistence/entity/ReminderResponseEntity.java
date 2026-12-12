package com.callback.backend.infrastructure.persistence.entity;

import com.callback.backend.domain.model.ReminderAnswer;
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
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Historia odpowiedzi na przypomnienie, także „Nie”, które niczego nie zamyka (READAI §8.3). */
@Entity
@Table(name = "reminder_responses")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReminderResponseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reminder_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private ReminderEntity reminder;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReminderAnswer response;

    @Column(name = "responded_at", nullable = false)
    private OffsetDateTime respondedAt;
}