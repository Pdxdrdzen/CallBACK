package com.callback.backend.application.strategy.impl;

import com.callback.backend.application.pipeline.MessageProcessingContext;
import com.callback.backend.application.strategy.PriorityEvaluationStrategy;
import com.callback.backend.infrastructure.persistence.entity.KeywordEntity;
import org.springframework.stereotype.Component;

/**
 * Punkty za słowa kluczowe (READAI §7.2): liczy się tylko najsilniejsze dopasowane słowo,
 * bez sumowania. Inaczej „pilne pilne pomocy” od obcej osoby przebiłoby wiadomość od babci.
 */
@Component
public class KeywordMatchStrategy implements PriorityEvaluationStrategy {

    @Override
    public int calculateScore(MessageProcessingContext context) {
        if (context.getMatchedKeywords() == null) {
            return 0;
        }
        return context.getMatchedKeywords().stream()
                .mapToInt(KeywordEntity::getWeight)
                .max()
                .orElse(0);
    }
}
