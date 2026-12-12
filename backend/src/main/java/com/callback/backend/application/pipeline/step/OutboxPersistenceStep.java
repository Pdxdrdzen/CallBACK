package com.callback.backend.application.pipeline.step;

import com.callback.backend.application.pipeline.IngestionPipelineStep;
import com.callback.backend.application.pipeline.MessageProcessingContext;
import com.callback.backend.infrastructure.persistence.entity.IncomingMessageEntity;
import com.callback.backend.infrastructure.persistence.entity.OutboxEventEntity;
import com.callback.backend.infrastructure.persistence.entity.UserEntity;
import com.callback.backend.infrastructure.persistence.repository.IncomingMessageJpaRepository;
import com.callback.backend.infrastructure.persistence.repository.OutboxEventJpaRepository;
import com.callback.backend.infrastructure.persistence.repository.UserJpaRepository;
import com.callback.backend.application.push.PushPayload;
import lombok.RequiredArgsConstructor;
import tools.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Zapisuje zdarzenie i – dla zdarzeń z priorytetem – wpis Outbox w jednej transakcji.
 * Payload ({@link PushPayload}) niesie tylko identyfikatory, typ i poziom: bez nadawcy i treści SMS-a (READAI §10, RODO).
 */
@Component
@RequiredArgsConstructor
public class OutboxPersistenceStep implements IngestionPipelineStep {

    private final IncomingMessageJpaRepository incomingMessageRepository;
    private final OutboxEventJpaRepository outboxEventRepository;
    private final UserJpaRepository userRepository;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional
    public void process(MessageProcessingContext context) {
        UserEntity recipient = userRepository.findById(context.getRecipientUserId())
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono odbiorcy komunikatu"));

        boolean classified = context.isPrioritized();
        boolean hasContent = context.getRawPayload() != null;

        IncomingMessageEntity message = IncomingMessageEntity.builder()
                .recipientUser(recipient)
                .eventId(context.getEventId())
                .eventType(context.getEventType())
                .occurredAt(context.getOccurredAt())
                .senderIdentifier(context.getSenderIdentifier())
                .rawContent(context.getRawPayload())
                .sanitizedContent(hasContent ? context.getSanitizedContent() : null)
                .calculatedPriority(classified ? context.getFinalPriorityLevel() : null)
                .priorityScore(classified ? context.getPriorityScore() : null)
                .status(context.isMerged() ? "MERGED" : "RECEIVED")
                .missedCallNotice(context.isMissedCallNotice())
                .mergedInto(context.getMergedInto())
                .build();

        // saveAndFlush: naruszenie UNIQUE (ten sam eventId) wychodzi tutaj, a nie dopiero przy commicie.
        IncomingMessageEntity savedMessage = incomingMessageRepository.saveAndFlush(message);
        context.setSavedMessage(savedMessage);

        if (!classified) {
            return;
        }

        String jsonPayload = objectMapper.writeValueAsString(PushPayload.event(
                recipient.getId(), context.getFinalPriorityLevel(), savedMessage.getId(), context.getEffectiveType()));

        OutboxEventEntity outboxEvent = OutboxEventEntity.builder()
                .aggregateType("INCOMING_MESSAGE")
                .aggregateId(savedMessage.getId().toString())
                .eventType("MESSAGE_RECEIVED")
                .payload(jsonPayload)
                .processed(false)
                .build();

        outboxEventRepository.save(outboxEvent);
    }

    @Override
    public int getOrder() {
        return 50;
    }
}