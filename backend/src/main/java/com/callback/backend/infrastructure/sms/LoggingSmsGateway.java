package com.callback.backend.infrastructure.sms;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Tryb symulacji: SMS nie wychodzi, a jego treść z kodem trafia do logu serwera.
 * Tylko do pracy lokalnej – kto czyta log, ten potwierdzi dowolny numer.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "callback.sms.provider", havingValue = "log", matchIfMissing = true)
public class LoggingSmsGateway implements SmsGateway {

    @Override
    public void send(String phone, String text) {
        log.warn("SMS (symulacja, nic nie wysłano) do {}: {}", phone, text);
    }
}
