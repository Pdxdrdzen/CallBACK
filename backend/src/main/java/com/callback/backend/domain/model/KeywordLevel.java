package com.callback.backend.domain.model;

/**
 * Poziom słowa kluczowego wybierany w aplikacji (READAI §7.2). Punkty są zapisywane w kolumnie
 * {@code weight} tabeli {@code emergency_keywords}.
 */
public enum KeywordLevel {
    MEDIUM(25),
    HIGH(40),
    HIGHEST(55);

    private final int points;

    KeywordLevel(int points) {
        this.points = points;
    }

    public int points() {
        return points;
    }

    /** Poziom dla zapisanych punktów; wartości pośrednie zaokrąglane w dół do najbliższego poziomu. */
    public static KeywordLevel fromPoints(int points) {
        if (points >= HIGHEST.points) {
            return HIGHEST;
        }
        if (points >= HIGH.points) {
            return HIGH;
        }
        return MEDIUM;
    }
}
