package com.callback.backend.common.security;

import com.callback.backend.common.exception.InvalidFieldException;

import java.nio.charset.StandardCharsets;

/** Zasady nowego hasła (P1-17). Te same reguły pokazuje aplikacja: {@code mobile/src/password.js}. */
public final class PasswordPolicy {

    public static final String REGEX =
            "(?s)^(?=.*\\p{Ll})(?=.*\\p{Lu})(?=.*[0-9])(?=.*[^\\p{L}\\p{N}\\s]).{8,}$";

    public static final String MESSAGE =
            "Hasło musi mieć co najmniej 8 znaków, małą i wielką literę, cyfrę i znak specjalny";

    /** BCrypt bierze pod uwagę najwyżej 72 bajty; polska litera to 2 bajty. */
    private static final int MAX_BYTES = 72;

    private PasswordPolicy() {
    }

    public static void requireHashable(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw new InvalidFieldException("password", "Hasło jest za długie");
        }
    }
}
