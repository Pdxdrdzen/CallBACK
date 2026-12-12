package com.callback.backend.common.exception;

/**
 * Zły e-mail lub hasło przy logowaniu → 401. Ten sam komunikat w obu przypadkach,
 * żeby nie zdradzać, czy konto o danym adresie istnieje.
 */
public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("Nieprawidłowy adres email lub hasło.");
    }
}