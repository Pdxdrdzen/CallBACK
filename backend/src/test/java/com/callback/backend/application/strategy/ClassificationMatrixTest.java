package com.callback.backend.application.strategy;

import com.callback.backend.application.pipeline.MessageProcessingContext;
import com.callback.backend.application.strategy.impl.ContactRoleStrategy;
import com.callback.backend.application.strategy.impl.KeywordMatchStrategy;
import com.callback.backend.config.PriorityScoringProperties;
import com.callback.backend.domain.model.KeywordLevel;
import com.callback.backend.domain.model.PriorityLevel;
import com.callback.backend.domain.model.PriorityRole;
import com.callback.backend.infrastructure.persistence.entity.ContactEntity;
import com.callback.backend.infrastructure.persistence.entity.KeywordEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * P1-1: klasyfikacja bez bazy i HTTP – czysta logika punktów (READAI §7).
 * Uzupełnia scenariusze S1–S8 ({@code PriorityScenariosTest}) o progi na granicach i pełną macierz
 * „rola kontaktu × poziom słowa kluczowego”.
 */
class ClassificationMatrixTest {

    private static PriorityEvaluator evaluator(PriorityScoringProperties properties) {
        return new PriorityEvaluator(List.of(new ContactRoleStrategy(properties), new KeywordMatchStrategy()));
    }

    /** Ewaluator, który dostaje gotową sumę punktów – do sprawdzania samych progów. */
    private static MessageProcessingContext evaluateScore(int score) {
        MessageProcessingContext context = new MessageProcessingContext();
        new PriorityEvaluator(List.of(c -> score)).evaluate(context);
        return context;
    }

    private static MessageProcessingContext context(String role, String keywordLevel) {
        MessageProcessingContext context = new MessageProcessingContext();
        if (!"UNKNOWN".equals(role)) {
            context.setMatchedContact(ContactEntity.builder().priorityRole(PriorityRole.valueOf(role)).build());
        }
        List<KeywordEntity> keywords = new ArrayList<>();
        if (!"NONE".equals(keywordLevel)) {
            keywords.add(KeywordEntity.builder().weight(KeywordLevel.valueOf(keywordLevel).points()).build());
        }
        context.setMatchedKeywords(keywords);
        return context;
    }

    @ParameterizedTest(name = "{0} pkt → {1}")
    @DisplayName("Progi z READAI §7.1 na granicach przedziałów")
    @CsvSource({
            "0, LOW", "24, LOW",
            "25, MEDIUM", "49, MEDIUM",
            "50, HIGH", "79, HIGH",
            "80, CRITICAL", "135, CRITICAL"
    })
    void thresholds(int score, PriorityLevel expected) {
        MessageProcessingContext context = evaluateScore(score);
        assertEquals(expected, context.getFinalPriorityLevel());
        assertEquals(score, context.getPriorityScore());
    }

    /**
     * Pełna macierz z domyślnymi punktami: rola (CRITICAL 80, HIGH 50, MEDIUM 25, LOW 10, NONE 0,
     * nieznany numer 0) + najsilniejsze słowo (brak 0, średni 25, wysoki 40, najwyższy 55).
     * „UNKNOWN” ze słowem = nieznany numer przy włączonej opcji (przy wyłączonej słowa nie są dopasowywane
     * wcześniej w potoku – S7).
     */
    @ParameterizedTest(name = "rola {0} + słowo {1} = {2} pkt → {3}")
    @DisplayName("Macierz: rola kontaktu × poziom słowa kluczowego")
    @CsvSource({
            "CRITICAL, NONE, 80, CRITICAL", "CRITICAL, MEDIUM, 105, CRITICAL",
            "CRITICAL, HIGH, 120, CRITICAL", "CRITICAL, HIGHEST, 135, CRITICAL",
            "HIGH, NONE, 50, HIGH", "HIGH, MEDIUM, 75, HIGH",
            "HIGH, HIGH, 90, CRITICAL", "HIGH, HIGHEST, 105, CRITICAL",
            "MEDIUM, NONE, 25, MEDIUM", "MEDIUM, MEDIUM, 50, HIGH",
            "MEDIUM, HIGH, 65, HIGH", "MEDIUM, HIGHEST, 80, CRITICAL",
            "LOW, NONE, 10, LOW", "LOW, MEDIUM, 35, MEDIUM",
            "LOW, HIGH, 50, HIGH", "LOW, HIGHEST, 65, HIGH",
            "NONE, NONE, 0, LOW", "NONE, MEDIUM, 25, MEDIUM",
            "NONE, HIGH, 40, MEDIUM", "NONE, HIGHEST, 55, HIGH",
            "UNKNOWN, NONE, 0, LOW", "UNKNOWN, HIGHEST, 55, HIGH"
    })
    void matrix(String role, String keywordLevel, int expectedScore, PriorityLevel expectedLevel) {
        MessageProcessingContext context = context(role, keywordLevel);
        evaluator(PriorityScoringProperties.defaults()).evaluate(context);
        assertEquals(expectedScore, context.getPriorityScore());
        assertEquals(expectedLevel, context.getFinalPriorityLevel());
    }

    @Test
    @DisplayName("Zwykła wiadomość dostaje dokładnie poziom roli nadawcy (READAI §7.2)")
    void plainMessageGetsRoleLevel() {
        PriorityEvaluator evaluator = evaluator(PriorityScoringProperties.defaults());
        for (PriorityRole role : List.of(PriorityRole.CRITICAL, PriorityRole.HIGH, PriorityRole.MEDIUM, PriorityRole.LOW)) {
            MessageProcessingContext context = context(role.name(), "NONE");
            evaluator.evaluate(context);
            assertEquals(PriorityLevel.valueOf(role.name()), context.getFinalPriorityLevel(), role.name());
        }
    }

    @Test
    @DisplayName("Kilka słów naraz liczy się jak najsilniejsze – obcy z „pilne pilne pomocy” nie przebija babci")
    void manyKeywordsDoNotBeatCriticalContact() {
        MessageProcessingContext stranger = context("UNKNOWN", "NONE");
        stranger.setMatchedKeywords(List.of(
                KeywordEntity.builder().weight(KeywordLevel.HIGH.points()).build(),
                KeywordEntity.builder().weight(KeywordLevel.HIGH.points()).build(),
                KeywordEntity.builder().weight(KeywordLevel.HIGHEST.points()).build()));
        evaluator(PriorityScoringProperties.defaults()).evaluate(stranger);

        assertEquals(55, stranger.getPriorityScore());
        assertEquals(PriorityLevel.HIGH, stranger.getFinalPriorityLevel());
    }

    @Test
    @DisplayName("Punkty za role z konfiguracji zmieniają wynik bez zmiany kodu")
    void rolePointsComeFromConfiguration() {
        PriorityScoringProperties custom = new PriorityScoringProperties(Map.of(PriorityRole.MEDIUM, 30), 5);

        MessageProcessingContext parents = context("MEDIUM", "MEDIUM");
        evaluator(custom).evaluate(parents);
        assertEquals(55, parents.getPriorityScore());
        assertEquals(PriorityLevel.HIGH, parents.getFinalPriorityLevel());

        MessageProcessingContext stranger = context("UNKNOWN", "NONE");
        evaluator(custom).evaluate(stranger);
        assertEquals(5, stranger.getPriorityScore());

        MessageProcessingContext grandma = context("CRITICAL", "NONE");
        evaluator(custom).evaluate(grandma);
        assertEquals(80, grandma.getPriorityScore(), "pozostałe role zostają przy wartościach domyślnych");
    }
}
