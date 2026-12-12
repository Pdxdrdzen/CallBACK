package com.callback.backend.domain.model;

/**
 * Typ zdarzenia z telefonu (READAI §6).
 * SMS i nieodebrane połączenie są klasyfikowane; odebrane i wychodzące nie dostają priorytetu,
 * ale są zapisywane, bo posłużą do zamykania przypomnień (READAI §8).
 */
public enum EventType {
    SMS(true, true),
    MISSED_CALL(true, false),
    ANSWERED_CALL(false, false),
    OUTGOING_CALL(false, false);

    private final boolean classified;
    private final boolean hasContent;

    EventType(boolean classified, boolean hasContent) {
        this.classified = classified;
        this.hasContent = hasContent;
    }

    public boolean isClassified() {
        return classified;
    }

    public boolean hasContent() {
        return hasContent;
    }
}