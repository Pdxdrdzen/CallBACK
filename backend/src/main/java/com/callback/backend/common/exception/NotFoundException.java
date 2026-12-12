package com.callback.backend.common.exception;

/**
 * Brak rekordu albo rekord należy do innego użytkownika → 404.
 * Oba przypadki dają ten sam kod i komunikat, żeby API nie zdradzało, że cudzy rekord istnieje (ochrona przed IDOR).
 */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}