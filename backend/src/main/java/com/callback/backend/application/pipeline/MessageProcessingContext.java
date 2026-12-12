package com.callback.backend.application.pipeline;

import com.callback.backend.domain.model.EventType;
import com.callback.backend.domain.model.PriorityLevel;
import com.callback.backend.infrastructure.persistence.entity.ContactEntity;
import com.callback.backend.infrastructure.persistence.entity.IncomingMessageEntity;
import com.callback.backend.infrastructure.persistence.entity.KeywordEntity;
import lombok.Data;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Data
public class MessageProcessingContext {

    private UUID eventId;
    private EventType eventType;
    private OffsetDateTime occurredAt;

    private String rawPayload;
    private String sanitizedContent;
    private String senderIdentifier;
    private UUID recipientUserId;

    private ContactEntity matchedContact;
    private List<KeywordEntity> matchedKeywords = new ArrayList<>();

    private int priorityScore = 0;
    private PriorityLevel finalPriorityLevel;

    /** SMS operatora „X dzwonił do Ciebie” – liczony jak nieodebrane połączenie (P1-14). */
    private boolean missedCallNotice;

    /** Wcześniejsze zdarzenie, do którego to dołączono (to samo nieodebrane połączenie); wtedy bez priorytetu i pusha. */
    private IncomingMessageEntity mergedInto;

    /** Zapisane zdarzenie (ustawia krok Outbox), potrzebne krokom po nim. */
    private IncomingMessageEntity savedMessage;

    public boolean isMerged() {
        return mergedInto != null;
    }

    /** Typ do klasyfikacji i liczników: SMS operatora liczy się jak nieodebrane połączenie. */
    public EventType getEffectiveType() {
        return missedCallNotice ? EventType.MISSED_CALL : eventType;
    }

    /** Czy zdarzenie dostaje priorytet, push i przypomnienie. */
    public boolean isPrioritized() {
        return eventType.isClassified() && !isMerged();
    }
}