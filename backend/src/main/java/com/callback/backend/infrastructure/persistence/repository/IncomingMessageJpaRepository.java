package com.callback.backend.infrastructure.persistence.repository;

import com.callback.backend.infrastructure.persistence.entity.IncomingMessageEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface IncomingMessageJpaRepository extends JpaRepository<IncomingMessageEntity, UUID> {
    List<IncomingMessageEntity> findAllByRecipientUserIdOrderByCreatedAtDesc(UUID recipientUserId);

    Optional<IncomingMessageEntity> findByRecipientUserIdAndEventId(UUID recipientUserId, UUID eventId);

    /** Kandydaci do połączenia z SMS-em operatora: zdarzenia użytkownika z okna czasu, jeszcze niedołączone. */
    List<IncomingMessageEntity> findAllByRecipientUserIdAndOccurredAtBetweenAndMergedIntoIsNullOrderByOccurredAtAsc(
            UUID recipientUserId, OffsetDateTime from, OffsetDateTime to);
}