package com.callback.backend.common.text;

/** Imię z formularza: bez spacji na brzegach, puste jako brak imienia. */
public final class Names {

    private Names() {
    }

    public static String normalize(String name) {
        return name == null || name.isBlank() ? null : name.strip();
    }
}
