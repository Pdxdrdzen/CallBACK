package com.callback.backend.common.text;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Dopasowanie słów kluczowych do treści SMS-a (READAI §7.3).
 *
 * <ul>
 *   <li>bez wielkości liter, według reguł polskich;</li>
 *   <li>bez polskich znaków: „pomoz” = „pomóż” (ł zamieniane osobno, bo NFD go nie rozkłada);</li>
 *   <li>interpunkcja i emoji to separatory: „POMOCY!!!” = „pomocy”;</li>
 *   <li>słowo kluczowe pasuje do <b>początku</b> wyrazu: „pomoc” łapie „pomocy”, „pilne” łapie „pilnego”,
 *       ale „pilne” nie pasuje do „niepilne”; liczby muszą być całym wyrazem („112” ≠ „1120”);</li>
 *   <li>fraza z kilku słów pasuje do kolejnych wyrazów: „nie żyje” w „babcia nie żyje”.</li>
 * </ul>
 */
public final class KeywordMatcher {

    private static final Locale POLISH = Locale.forLanguageTag("pl");
    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern SEPARATORS = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern DIGITS = Pattern.compile("\\p{N}+");

    private KeywordMatcher() {
    }

    /** Małe litery, bez polskich znaków i innych znaków diakrytycznych. */
    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String lower = text.toLowerCase(POLISH).replace('ł', 'l');
        return COMBINING_MARKS.matcher(Normalizer.normalize(lower, Normalizer.Form.NFD)).replaceAll("");
    }

    /** Wyrazy po normalizacji; interpunkcja, spacje i emoji je rozdzielają. */
    public static List<String> words(String text) {
        return Arrays.stream(SEPARATORS.split(normalize(text)))
                .filter(word -> !word.isEmpty())
                .toList();
    }

    /**
     * Czy fraza kluczowa występuje w tekście. Obie strony podaje się jako wynik {@link #words(String)},
     * żeby treść SMS-a normalizować raz, a nie dla każdego słowa kluczowego.
     */
    public static boolean matches(List<String> keywordWords, List<String> textWords) {
        if (keywordWords.isEmpty() || keywordWords.size() > textWords.size()) {
            return false;
        }
        for (int start = 0; start <= textWords.size() - keywordWords.size(); start++) {
            if (matchesAt(keywordWords, textWords, start)) {
                return true;
            }
        }
        return false;
    }

    public static boolean matches(String keyword, String text) {
        return matches(words(keyword), words(text));
    }

    private static boolean matchesAt(List<String> keywordWords, List<String> textWords, int start) {
        for (int i = 0; i < keywordWords.size(); i++) {
            if (!wordMatches(keywordWords.get(i), textWords.get(start + i))) {
                return false;
            }
        }
        return true;
    }

    /** Liczby się nie odmieniają, więc „112” musi być całym wyrazem; słowa pasują po początku. */
    private static boolean wordMatches(String keywordWord, String textWord) {
        return DIGITS.matcher(keywordWord).matches() ? textWord.equals(keywordWord) : textWord.startsWith(keywordWord);
    }
}