package com.callback.backend.application.strategy.impl;

import com.callback.backend.application.pipeline.MessageProcessingContext;
import com.callback.backend.application.strategy.PriorityEvaluationStrategy;
import com.callback.backend.config.PriorityScoringProperties;
import com.callback.backend.infrastructure.persistence.entity.ContactEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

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
