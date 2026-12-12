package com.callback.backend.common.text;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class MissedCallNoticesTest {

    private static final String NUMBER = "600200300";

    @ParameterizedTest
    @ValueSource(strings = {
            // treść zaobserwowana w teście na telefonie (SPIKE.md)
            "Numer 600200300 dzwonil do Ciebie 1 raz(y), ostatnio 12.12 o 10:35, ale nie nagral wiadomosci.",
            "Numer +48 600 200 300 dzwonił do Ciebie, ale nie nagrał wiadomości",
            "Abonent 600-200-300 probowal sie z Toba polaczyc",
            "Nieodebrane połączenie od 600200300",
            "Missed call from +48600200300"})
    void operatorNoticesAreRecognized(String content) {
        assertThat(MissedCallNotices.isNotice(content, NUMBER)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "dzwoniłam do ciebie, POMOCY",       // zwykły SMS od babci – bez jej numeru
            "zadzwoń do mnie 600200300",          // numer, ale bez zwrotu operatora
            "Numer 600999999 dzwonil do Ciebie",  // inny numer niż nadawca
            ""})
    void ordinaryMessagesAreNotNotices(String content) {
        assertThat(MissedCallNotices.isNotice(content, NUMBER)).isFalse();
    }

    @org.junit.jupiter.api.Test
    void withoutSenderNumberNothingIsANotice() {
        assertThat(MissedCallNotices.isNotice("Numer 600200300 dzwonil do Ciebie", "")).isFalse();
        assertThat(MissedCallNotices.isNotice(null, NUMBER)).isFalse();
    }
}