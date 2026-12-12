package com.callback.backend.common.text;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Reguły dopasowania z READAI §7.3.
 */
class KeywordMatcherTest {

    @Test
    void normalizeRemovesPolishCharactersIncludingL() {
        assertEquals("zazolc gesla jazn", KeywordMatcher.normalize("ZAŻÓŁĆ GĘŚLĄ JAŹŃ"));
        assertEquals("lodz", KeywordMatcher.normalize("Łódź"));
    }

    @Test
    void wordsIgnorePunctuationAndEmoji() {
        assertEquals(List.of("pomocy", "babcia", "upadla"), KeywordMatcher.words("POMOCY!!! 🚑 Babcia upadła..."));
    }

    @ParameterizedTest(name = "„{0}” pasuje do „{1}”")
    @CsvSource(delimiter = '|', value = {
            "pomocy | POMOCY!!!",
            "pomóż  | pomoz mi",
            "pomoz  | POMÓŻ",
            "pilne  | To pilne.",
            "pilne  | sprawa pilnego charakteru",
            "pomoc  | potrzebuję pomocy",
            "wypadek| Miałam wypadek, nic mi nie jest",
            "szpital| jestem w szpitalu",
            "nie żyje | dziadek nie żyje",
            "112    | dzwoń na 112",
            "łódź   | jestem w LODZI"
    })
    void matches(String keyword, String text) {
        assertTrue(KeywordMatcher.matches(keyword.strip(), text));
    }

    @ParameterizedTest(name = "„{0}” nie pasuje do „{1}”")
    @CsvSource(delimiter = '|', value = {
            "pilne  | to niepilne",
            "pomoc  | bezpomocny",
            "pomocy | pomoc",
            "nie żyje | nie, on żyje",
            "nie żyje | żyje nie",
            "szpital| szpita",
            "112    | 1120"
    })
    void doesNotMatch(String keyword, String text) {
        assertFalse(KeywordMatcher.matches(keyword.strip(), text));
    }

    @Test
    void emptyKeywordOrTextNeverMatches() {
        assertFalse(KeywordMatcher.matches("!!!", "!!! pomocy"));
        assertFalse(KeywordMatcher.matches("pomocy", ""));
        assertFalse(KeywordMatcher.matches("pomocy", null));
    }
}