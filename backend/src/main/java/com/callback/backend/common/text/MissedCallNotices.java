package com.callback.backend.common.text;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Rozpoznaje SMS-y operatora o nieodebranym połączeniu (READAI §9, SPIKE: „Numer … dzwonil do Ciebie …
 * ale nie nagral wiadomosci”). Operator wysyła je z numerem dzwoniącego jako nadawcą, więc bez tego
 * wyglądałyby jak zwykłe SMS-y od tej osoby.
 *
 * <p>Warunki są dwa i oba muszą być spełnione, żeby zwykły SMS od bliskiej osoby („dzwoniłam do ciebie,
 * POMOCY”) nie stracił słów kluczowych:
 * <ol>
 *   <li>treść zawiera typowy zwrot operatora (po normalizacji, bez polskich znaków);</li>
 *   <li>treść zawiera numer nadawcy – operator go podaje, a osoba pisząca do nas zwykle nie wpisuje własnego.</li>
 * </ol>
 */
public final class MissedCallNotices {

    private static final List<Pattern> PHRASES = List.of(
            Pattern.compile("\\bdzwonil(a)?\\b"),
            Pattern.compile("\\bprobowal(a)? (sie )?(z toba )?(polaczyc|dodzwonic|skontaktowac)"),
            Pattern.compile("\\bnie (nagral|zostawil)(a)? wiadomosci"),
            Pattern.compile("\\bnieodebran\\p{L}* polaczen"),
            Pattern.compile("\\bmissed call"));

    private static final Pattern NON_DIGITS = Pattern.compile("\\D+");

    private MissedCallNotices() {
    }

    /**
     * @param content        treść SMS-a
     * @param nationalNumber numer nadawcy bez prefiksu kraju, np. {@code 600100300}; pusty = nie da się sprawdzić
     */
    public static boolean isNotice(String content, String nationalNumber) {
        if (content == null || nationalNumber == null || nationalNumber.isEmpty()) {
            return false;
        }
        String normalized = String.join(" ", KeywordMatcher.words(content));
        boolean phrase = PHRASES.stream().anyMatch(p -> p.matcher(normalized).find());
        return phrase && NON_DIGITS.matcher(content).replaceAll("").contains(nationalNumber);
    }
}