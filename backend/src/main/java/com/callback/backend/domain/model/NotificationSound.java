package com.callback.backend.domain.model;

/** Dźwięk powiadomienia (READAI §8.1). Konkretny plik dźwięku wybiera aplikacja. */
public enum NotificationSound {
    /** Głośny dźwięk alarmowy. */
    ALARM,
    /** Wyraźny dźwięk. */
    LOUD,
    /** Standardowy dźwięk powiadomienia. */
    DEFAULT,
    /** Bez dźwięku. */
    SILENT
}