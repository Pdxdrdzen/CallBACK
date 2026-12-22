package com.callback.backend.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Potwierdzanie numeru telefonu przed rejestracją (P1-17); kod i token tylko jako skróty. */
@Entity
@Table(name = "phone_verifications")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PhoneVerificationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "phone_number", nullable = false, unique = true, length = 30)
    private String phoneNumber;

    @Column(name = "code_hash", length = 100)
    private String codeHash;

    @Column(name = "code_expires_at")
    private OffsetDateTime codeExpiresAt;

    /** Błędne próby wpisania obecnego kodu. */
    @Column(nullable = false)
    private int attempts;

    @Column(name = "last_sent_at", nullable = false)
    private OffsetDateTime lastSentAt;

    /** Początek doby, w której liczone są wysłane kody. */
    @Column(name = "window_start", nullable = false)
    private OffsetDateTime windowStart;

    @Column(name = "sent_in_window", nullable = false)
    private int sentInWindow;

    @Column(name = "token_hash", unique = true, length = 64)
    private String tokenHash;

    @Column(name = "token_expires_at")
    private OffsetDateTime tokenExpiresAt;
}
