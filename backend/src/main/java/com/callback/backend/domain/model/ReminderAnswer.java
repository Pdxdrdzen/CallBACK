package com.callback.backend.domain.model;

/**
 * Odpowiedź użytkownika na przypomnienie (READAI §8.3).
 */
public enum ReminderAnswer {
    /** Zareagowałem – zamyka przypomnienie. */
    YES,
    /** Jeszcze nie – tylko zapis w historii, przypomnienia idą dalej w tym samym rytmie. */
    NO,
    /** Oddzwoniłem (nieodebrane połączenie) – zamyka przypomnienie. */
    CALLED_BACK
}