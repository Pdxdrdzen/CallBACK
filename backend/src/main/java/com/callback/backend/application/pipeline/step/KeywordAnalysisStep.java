package com.callback.backend.application.pipeline.step;

import com.callback.backend.application.pipeline.IngestionPipelineStep;
import com.callback.backend.application.pipeline.MessageProcessingContext;
import com.callback.backend.common.text.KeywordMatcher;
import com.callback.backend.infrastructure.persistence.entity.KeywordEntity;
import com.callback.backend.infrastructure.persistence.repository.KeywordJpaRepository;
import com.callback.backend.infrastructure.persistence.repository.UserJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Szuka słów kluczowych użytkownika w treści SMS-a według reguł z {@link KeywordMatcher} (READAI §7.3).
 * Dla numeru spoza kontaktów słowa działają tylko po włączeniu ustawienia (READAI §7.2, S7/S8),
 * żeby spam ze słowem alarmowym nie podnosił priorytetu. Kontakt z rolą NONE to nadal kontakt –
 * dla niego słowa działają zawsze.
 */
@Component
@RequiredArgsConstructor
public class KeywordAnalysisStep implements IngestionPipelineStep {

    private final KeywordJpaRepository keywordRepository;
    private final UserJpaRepository userRepository;

    @Override
    public void process(MessageProcessingContext context) {
        // SMS operatora to szablon, a nie słowa nadawcy (P1-14); dołączone zdarzenie nie ma priorytetu.
        if (!context.isPrioritized() || context.isMissedCallNotice()) {
            return;
        }
        if (context.getMatchedContact() == null && !keywordsFromUnknownNumbers(context)) {
            return;
        }
        List<String> words = KeywordMatcher.words(context.getSanitizedContent());
        List<KeywordEntity> userKeywords = keywordRepository.findAllByUserId(context.getRecipientUserId());

        List<KeywordEntity> matched = userKeywords.stream()
                .filter(k -> KeywordMatcher.matches(KeywordMatcher.words(k.getKeyword()), words))
                .toList();

        context.setMatchedKeywords(matched);
    }

    private boolean keywordsFromUnknownNumbers(MessageProcessingContext context) {
        return userRepository.findById(context.getRecipientUserId())
                .map(user -> user.isKeywordsFromUnknownNumbers())
                .orElse(false);
    }

    @Override
    public int getOrder() {
        return 30;
    }
}