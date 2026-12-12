package com.callback.backend.application.pipeline.step;

import com.callback.backend.application.pipeline.IngestionPipelineStep;
import com.callback.backend.application.pipeline.MessageProcessingContext;
import com.callback.backend.common.text.KeywordMatcher;
import com.callback.backend.infrastructure.persistence.entity.KeywordEntity;
import com.callback.backend.infrastructure.persistence.repository.KeywordJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Szuka słów kluczowych użytkownika w treści SMS-a według reguł z {@link KeywordMatcher} (READAI §7.3).
 */
@Component
@RequiredArgsConstructor
public class KeywordAnalysisStep implements IngestionPipelineStep {

    private final KeywordJpaRepository keywordRepository;

    @Override
    public void process(MessageProcessingContext context) {
        if (!context.getEventType().isClassified()) {
            return;
        }
        List<String> words = KeywordMatcher.words(context.getSanitizedContent());
        List<KeywordEntity> userKeywords = keywordRepository.findAllByUserId(context.getRecipientUserId());

        List<KeywordEntity> matched = userKeywords.stream()
                .filter(k -> KeywordMatcher.matches(KeywordMatcher.words(k.getKeyword()), words))
                .toList();

        context.setMatchedKeywords(matched);
    }

    @Override
    public int getOrder() {
        return 30;
    }
}