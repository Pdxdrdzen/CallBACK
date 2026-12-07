package com.callback.backend.application.strategy.impl;

import com.callback.backend.application.pipeline.MessageProcessingContext;
import com.callback.backend.application.strategy.PriorityEvaluationStrategy;
import com.callback.backend.config.PriorityScoringProperties;
import com.callback.backend.infrastructure.persistence.entity.ContactEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Punkty za rolę nadawcy (READAI §7.2): NONE 0, LOW 10, MEDIUM 25, HIGH 50, CRITICAL 80,
 * numer spoza kontaktów 0. Wartości z {@link PriorityScoringProperties}.
 */
@Component
@RequiredArgsConstructor
public class ContactRoleStrategy implements PriorityEvaluationStrategy {

    private final PriorityScoringProperties properties;

    @Override
    public int calculateScore(MessageProcessingContext context) {
        ContactEntity contact = context.getMatchedContact();
        if (contact == null || contact.getPriorityRole() == null) {
            return properties.unknownSenderPoints();
        }
        return properties.pointsFor(contact.getPriorityRole());
    }
}
