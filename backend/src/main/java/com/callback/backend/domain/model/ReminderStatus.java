package com.callback.backend.domain.model;

/**
 * Stan przypomnienia (READAI §8.3, §8.5).
 * Tylko OPEN wysyła kolejne przypomnienia; pozostałe są końcowe.
 */
public enum ReminderStatus {
    OPEN,
    /** Użytkownik odpowiedział „Tak”. */
    ACKNOWLEDGED,
    /** Użytkownik nacisnął „Oddzwoniłem”. */
    CALLED_BACK,
    /** Telefon zgłosił połączenie wychodzące do tej osoby albo odebrane od niej. */
    AUTO_CLOSED,
    /** Minął limit czasu dla poziomu (HIGH: 12 h); zdarzenie zostaje w historii jako nieobsłużone. */
    EXPIRED
}