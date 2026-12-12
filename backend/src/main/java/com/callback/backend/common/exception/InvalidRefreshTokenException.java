package com.callback.backend.common.exception;

/** Refresh token nieznany, wygasły albo już użyty → 401; aplikacja musi zalogować się ponownie. */
public class InvalidRefreshTokenException extends RuntimeException {

    public InvalidRefreshTokenException() {
        super("Sesja wygasła. Zaloguj się ponownie.");
    }
}
