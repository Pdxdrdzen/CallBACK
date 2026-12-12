package com.callback.backend.common.exception;

/**
 * Błąd jednego pola formularza wykryty w serwisie, a nie przez adnotacje walidacyjne
 * (np. numer, którego nie da się sprowadzić do E.164, albo duplikat numeru).
 * {@code ApiExceptionHandler} zwraca go jako {@code fields.<pole>}, więc aplikacja pokaże
 * komunikat pod właściwym polem.
 */
public class InvalidFieldException extends IllegalArgumentException {

    private final String field;

    public InvalidFieldException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}