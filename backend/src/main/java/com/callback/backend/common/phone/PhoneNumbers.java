package com.callback.backend.common.phone;

import com.callback.backend.common.exception.InvalidFieldException;
import com.google.i18n.phonenumbers.NumberParseException;
import com.google.i18n.phonenumbers.PhoneNumberUtil;
import com.google.i18n.phonenumbers.Phonenumber.PhoneNumber;

import java.util.Optional;

/**
 * Sprowadza numery telefonów do formatu E.164 (np. {@code +48600100200}), żeby ten sam numer
 * zapisany jako „600 100 200”, „+48 600-100-200” czy „0048600100200” był w bazie jednym napisem.
 *
 * <p>Numery bez prefiksu kraju traktujemy jako polskie ({@link #DEFAULT_REGION}). Sprawdzamy
 * tylko, czy numer jest <em>możliwy</em> (długość dla danego kraju), a nie czy należy do
 * przydzielonego zakresu: biblioteka mogłaby odrzucić świeżo uruchomiony zakres numerów.
 *
 * <p>Nadawca SMS-a bywa nazwą („Orange”, „mBank”) albo krótkim numerem usługi – wtedy
 * {@link #toE164} zwraca pusty wynik i nadawca jest traktowany jak nieznany.
 */
public final class PhoneNumbers {

    public static final String DEFAULT_REGION = "PL";

    private static final PhoneNumberUtil UTIL = PhoneNumberUtil.getInstance();

    private PhoneNumbers() {
    }

    /**
     * Numer podany przez użytkownika w formularzu; błąd trafia pod pole {@code phoneNumber}.
     */
    public static String requireE164(String raw) {
        return toE164(raw).orElseThrow(
                () -> new InvalidFieldException("phoneNumber", "Wprowadź poprawny numer telefonu"));
    }

    /**
     * Numer do rejestracji: musi istnieć i być komórkowy, bo dostanie SMS z kodem. Tu sprawdzenie jest
     * ostrzejsze niż w kontaktach (np. 123456789 ma dobrą długość, ale nie jest numerem komórkowym).
     */
    public static String requireMobile(String raw) {
        return toE164(raw).filter(PhoneNumbers::isMobile).orElseThrow(
                () -> new InvalidFieldException("phoneNumber", "To nie jest numer komórkowy. Sprawdź, czy jest poprawny."));
    }

    private static boolean isMobile(String e164) {
        try {
            PhoneNumberUtil.PhoneNumberType type = UTIL.getNumberType(UTIL.parse(e164, DEFAULT_REGION));
            return type == PhoneNumberUtil.PhoneNumberType.MOBILE
                    || type == PhoneNumberUtil.PhoneNumberType.FIXED_LINE_OR_MOBILE;
        } catch (NumberParseException e) {
            return false;
        }
    }

    /** Numer bez prefiksu kraju („600100300” dla „+48600100300”) – tak operatorzy podają go w SMS-ach. */
    public static Optional<String> nationalNumber(String raw) {
        return toE164(raw).map(e164 -> {
            try {
                return UTIL.getNationalSignificantNumber(UTIL.parse(e164, DEFAULT_REGION));
            } catch (NumberParseException e) {
                return "";
            }
        }).filter(number -> !number.isEmpty());
    }

    public static Optional<String> toE164(String raw) {
        if (raw == null || raw.isBlank() || raw.chars().anyMatch(Character::isLetter)) {
            return Optional.empty();
        }
        try {
            PhoneNumber number = UTIL.parse(raw.strip(), DEFAULT_REGION);
            if (!UTIL.isPossibleNumber(number)) {
                return Optional.empty();
            }
            return Optional.of(UTIL.format(number, PhoneNumberUtil.PhoneNumberFormat.E164));
        } catch (NumberParseException e) {
            return Optional.empty();
        }
    }
}