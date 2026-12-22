package com.callback.backend.infrastructure.sms;

/** Wysyłka SMS-ów. Dostawcę wybiera {@code callback.sms.provider}. */
public interface SmsGateway {

    /** @param phone numer w formacie E.164 */
    void send(String phone, String text);
}
