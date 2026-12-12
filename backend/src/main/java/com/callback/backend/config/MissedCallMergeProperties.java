package com.callback.backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Okno łączenia SMS-a operatora z nieodebranym połączeniem (READAI §9: „~2 min”).
 * Zmiana bez zmiany kodu: {@code callback.missed-call-merge.window=3m}.
 */
@ConfigurationProperties(prefix = "callback.missed-call-merge")
public record MissedCallMergeProperties(Duration window) {

    public MissedCallMergeProperties {
        window = window == null ? Duration.ofMinutes(2) : window;
    }
}