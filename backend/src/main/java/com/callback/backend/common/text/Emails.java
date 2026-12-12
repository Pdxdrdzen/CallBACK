package com.callback.backend.common.text;

import java.util.Locale;

/** Adresy e-mail w jednej postaci (P2-4): bez spacji na brzegach, małymi literami. */
public final class Emails {

    private Emails() {
    }

    /**
     * {@code " Jan@Example.PL "} → {@code "jan@example.pl"}. Część lokalna (przed @) formalnie może
     * rozróżniać wielkość liter (RFC 5321), ale żaden popularny dostawca tego nie robi, a dwa konta
     * „Jan@…” i „jan@…” to prawie zawsze pomyłka. {@link Locale#ROOT}, żeby nie zależeć od języka
     * systemu (np. tureckie „I” → „ı”).
     */
    public static String normalize(String email) {
        return email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    }
}
