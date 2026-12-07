package com.callback.backend.application.strategy.impl;

import com.callback.backend.application.pipeline.MessageProcessingContext;
import com.callback.backend.domain.model.KeywordLevel;
import com.callback.backend.infrastructure.persistence.entity.KeywordEntity;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class KeywordMatchStrategyTest {

    private final KeywordMatchStrategy strategy = new KeywordMatchStrategy();

    private static MessageProcessingContext contextWith(KeywordLevel... levels) {
        MessageProcessingContext context = new MessageProcessingContext();
        List<KeywordEntity> keywords = Arrays.stream(levels)
                .map(level -> KeywordEntity.builder().weight(level.points()).build())
                .toList();
        context.setMatchedKeywords(keywords);
        return context;
    }

    @Test
    void noKeywordsGivesZero() {
        assertEquals(0, strategy.calculateScore(contextWith()));
    }

    @Test
    void singleKeywordGivesItsLevelPoints() {
        assertEquals(55, strategy.calculateScore(contextWith(KeywordLevel.HIGHEST)));
    }

    @Test
    void onlyStrongestKeywordCountsNotTheSum() {
        assertEquals(55, strategy.calculateScore(
                contextWith(KeywordLevel.MEDIUM, KeywordLevel.MEDIUM, KeywordLevel.HIGHEST, KeywordLevel.HIGH)));
    }

    @Test
    void levelPointsFollowReadai() {
        assertEquals(25, KeywordLevel.MEDIUM.points());
        assertEquals(40, KeywordLevel.HIGH.points());
        assertEquals(55, KeywordLevel.HIGHEST.points());
    }

    @Test
    void storedPointsMapBackToLevel() {
        assertEquals(KeywordLevel.MEDIUM, KeywordLevel.fromPoints(25));
        assertEquals(KeywordLevel.HIGH, KeywordLevel.fromPoints(40));
        assertEquals(KeywordLevel.HIGHEST, KeywordLevel.fromPoints(55));
    }
}
