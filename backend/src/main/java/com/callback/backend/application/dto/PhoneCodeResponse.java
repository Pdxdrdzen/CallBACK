package com.callback.backend.application.dto;

/** Numer w E.164, po ilu sekundach można poprosić o kolejny kod i ile sekund działa ten. */
public record PhoneCodeResponse(String phoneNumber, long resendAfter, long expiresIn) {
}
