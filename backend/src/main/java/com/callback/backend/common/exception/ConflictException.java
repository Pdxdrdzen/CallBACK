package com.callback.backend.common.exception;

/**
 * Zapis koliduje z istniejącym rekordem (duplikat) → 409. Pole pozwala aplikacji pokazać błąd pod właściwym polem formularza.
 */
public class ConflictException extends RuntimeException {

    private final String field;

    public ConflictException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}