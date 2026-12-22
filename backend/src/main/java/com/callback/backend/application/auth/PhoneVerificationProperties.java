package com.callback.backend.application.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Potwierdzanie numeru telefonu (P1-17).
 *
 * @param codeTtl     jak długo działa kod
 * @param tokenTtl    ile czasu jest na dokończenie rejestracji po podaniu kodu
 * @param resendAfter najkrótszy odstęp między kodami na ten sam numer
 * @param maxAttempts ile razy można pomylić jeden kod
 * @param maxPerDay   ile kodów na dobę dostanie jeden numer
 */
@ConfigurationProperties(prefix = "callback.phone-verification")
public record PhoneVerificationProperties(Duration codeTtl, Duration tokenTtl, Duration resendAfter,
                                          Integer maxAttempts, Integer maxPerDay) {

    public PhoneVerificationProperties {
        codeTtl = codeTtl != null ? codeTtl : Duration.ofMinutes(10);
        tokenTtl = tokenTtl != null ? tokenTtl : Duration.ofMinutes(30);
        resendAfter = resendAfter != null ? resendAfter : Duration.ofSeconds(60);
        maxAttempts = maxAttempts != null ? maxAttempts : 5;
        maxPerDay = maxPerDay != null ? maxPerDay : 5;
    }
}
