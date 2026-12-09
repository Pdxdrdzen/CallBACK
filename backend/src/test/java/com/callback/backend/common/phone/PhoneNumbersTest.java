package com.callback.backend.common.phone;

import com.callback.backend.common.exception.InvalidFieldException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PhoneNumbersTest {

    @ParameterizedTest
    @ValueSource(strings = {"600100200", "600 100 200", "600-100-200", "+48600100200", "+48 600 100 200", "0048600100200", "(+48) 600 100 200"})
    void polishFormatsGiveTheSameNumber(String raw) {
        assertEquals(Optional.of("+48600100200"), PhoneNumbers.toE164(raw));
    }

    @Test
    void foreignNumberKeepsItsCountryCode() {
        assertEquals(Optional.of("+442079460958"), PhoneNumbers.toE164("+44 20 7946 0958"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "Orange", "mBank", "8080", "12345"})
    void senderNamesAndShortCodesAreNotNumbers(String raw) {
        assertTrue(PhoneNumbers.toE164(raw).isEmpty());
    }

    @Test
    void requireE164ReportsThePhoneField() {
        InvalidFieldException ex = assertThrows(InvalidFieldException.class, () -> PhoneNumbers.requireE164("abc"));
        assertEquals("phoneNumber", ex.getField());
    }
}