package com.callback.backend.domain.model;

import java.util.Map;

/**
 * Jak powiadamiać o zdarzeniu danego poziomu (READAI §8.1).
 *
 * @param overrideDnd czy omijać tryb „Nie przeszkadzać” – tylko CRITICAL i HIGH (wymaga zgody użytkownika w Androidzie)
 */
public record NotificationRule(PriorityLevel level, NotificationSound sound, VibrationPattern vibration, boolean overrideDnd) {

    /** Wartości domyślne z tabeli READAI §8.1. */
    public static NotificationRule defaultFor(PriorityLevel level) {
        return switch (level) {
            case CRITICAL -> new NotificationRule(level, NotificationSound.ALARM, VibrationPattern.LONG, true);
            case HIGH -> new NotificationRule(level, NotificationSound.LOUD, VibrationPattern.SHORT, false);
            case MEDIUM -> new NotificationRule(level, NotificationSound.DEFAULT, VibrationPattern.DEFAULT, false);
            case LOW -> new NotificationRule(level, NotificationSound.SILENT, VibrationPattern.NONE, false);
        };
    }

    public static boolean dndAllowed(PriorityLevel level) {
        return level == PriorityLevel.CRITICAL || level == PriorityLevel.HIGH;
    }

    /** Pola do danych pusha FCM (same napisy). */
    public Map<String, String> toPushData() {
        return Map.of("sound", sound.name(), "vibration", vibration.name(), "overrideDnd", Boolean.toString(overrideDnd));
    }
}