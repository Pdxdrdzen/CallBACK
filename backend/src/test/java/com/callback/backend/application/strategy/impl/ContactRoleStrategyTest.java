package com.callback.backend.application.strategy.impl;

import com.callback.backend.application.pipeline.MessageProcessingContext;
import com.callback.backend.config.PriorityScoringProperties;
import com.callback.backend.domain.model.PriorityRole;
import com.callback.backend.infrastructure.persistence.entity.ContactEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ContactRoleStrategyTest {

    private final ContactRoleStrategy strategy = new ContactRoleStrategy(PriorityScoringProperties.defaults());

    private static MessageProcessingContext contextWith(PriorityRole role) {
        MessageProcessingContext context = new MessageProcessingContext();
        context.setMatchedContact(ContactEntity.builder().priorityRole(role).build());
        return context;
    }

    @ParameterizedTest(name = "{0} -> {1} pkt")
    @CsvSource({
            "NONE, 0",
            "LOW, 10",
            "MEDIUM, 25",
            "HIGH, 50",
            "CRITICAL, 80"
    })
    void defaultPointsFollowReadai(PriorityRole role, int expected) {
        assertEquals(expected, strategy.calculateScore(contextWith(role)));
    }

    @Test
    void unknownSenderGetsZero() {
        assertEquals(0, strategy.calculateScore(new MessageProcessingContext()));
    }

    @Test
    void contactWithoutRoleIsTreatedAsUnknown() {
        assertEquals(0, strategy.calculateScore(contextWith(null)));
    }

    @Test
    void pointsCanBeOverriddenInConfiguration() {
        PriorityScoringProperties custom =
                new PriorityScoringProperties(Map.of(PriorityRole.MEDIUM, 30), 5);
        ContactRoleStrategy customStrategy = new ContactRoleStrategy(custom);

        assertEquals(30, customStrategy.calculateScore(contextWith(PriorityRole.MEDIUM)));
        assertEquals(80, customStrategy.calculateScore(contextWith(PriorityRole.CRITICAL)), "pozostałe role bez zmian");
        assertEquals(5, customStrategy.calculateScore(new MessageProcessingContext()));
    }
}
