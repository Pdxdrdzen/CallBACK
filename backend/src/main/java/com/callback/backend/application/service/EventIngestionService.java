package com.callback.backend.application.service;

import com.callback.backend.application.dto.IncomingEventCommand;
import com.callback.backend.application.dto.IngestionResult;
import com.callback.backend.application.pipeline.MessageIngestionPipeline;
import com.callback.backend.common.exception.NotFoundException;
import com.callback.backend.infrastructure.persistence.entity.IncomingMessageEntity;
import com.callback.backend.infrastructure.persistence.entity.UserEntity;
import com.callback.backend.infrastructure.persistence.repository.IncomingMessageJpaRepository;
import com.callback.backend.infrastructure.persistence.repository.UserJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

/**
 * Przyjmuje zdarzenie zalogowanego użytkownika i pilnuje idempotencji po {@code eventId}.
 * Ponowna wysyłka (brak potwierdzenia, telefon wraca do sieci) zwraca wynik pierwszego przyjęcia
 * i nie uruchamia potoku drugi raz, więc nie ma drugiego pusha.
 */
@Service
@RequiredArgsConstructor
public class EventIngestionService {

    public static final String PROCESSED = "PROCESSED";
    public static final String DUPLICATE = "DUPLICATE";

    private final UserJpaRepository userRepository;
    private final IncomingMessageJpaRepository messageRepository;
    private final MessageIngestionPipeline pipeline;

    public IngestionResult ingest(String userEmail, IncomingEventCommand command) {
        UserEntity user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new NotFoundException("Nie znaleziono użytkownika."));

        Optional<IncomingMessageEntity> existing = find(user.getId(), command.eventId());
        if (existing.isPresent()) {
            return result(existing.get(), DUPLICATE);
        }

        try {
            pipeline.execute(user.getId(), command);
        } catch (DataIntegrityViolationException e) {
            // Dwie wysyłki tego samego zdarzenia w tej samej chwili: drugą zatrzymuje UNIQUE w bazie.
            return find(user.getId(), command.eventId())
                    .map(message -> result(message, DUPLICATE))
                    .orElseThrow(() -> e);
        }

        return result(find(user.getId(), command.eventId()).orElseThrow(), PROCESSED);
    }

    /** Dla zdarzenia dołączonego do wcześniejszego (P1-14) priorytet bierzemy z tamtego. */
    private IngestionResult result(IncomingMessageEntity message, String status) {
        IncomingMessageEntity mergedInto = message.getMergedInto() == null ? null
                : messageRepository.findById(message.getMergedInto().getId()).orElse(null);
        return IngestionResult.of(message, status, mergedInto);
    }

    private Optional<IncomingMessageEntity> find(UUID userId, UUID eventId) {
        return messageRepository.findByRecipientUserIdAndEventId(userId, eventId);
    }
}