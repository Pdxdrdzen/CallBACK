package com.callback.backend.infrastructure.notification;

import com.callback.backend.application.push.PushPayload;
import com.callback.backend.application.service.NotificationRuleService;
import com.callback.backend.domain.model.PriorityLevel;
import com.callback.backend.infrastructure.persistence.entity.UserDeviceEntity;
import com.callback.backend.infrastructure.persistence.repository.UserDeviceJpaRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Wysyłka pusha na wszystkie urządzenia odbiorcy (P1-5). Push jest wiadomością z samymi danymi ({@code data}),
 * bez tytułu i treści: aplikacja sama buduje tekst („Babcia dzwoniła 35 minut temu”) po pobraniu szczegółów
 * z serwera (READAI §8.2, §10). W logach są tylko identyfikatory (P2-7).
 *
 * <ul>
 *   <li>brak urządzeń – zdarzenie jest w historii, push pomijany z wpisem w logu (READAI §9);</li>
 *   <li>nieaktualny token – usuwany od razu, bez ponawiania;</li>
 *   <li>chwilowy błąd FCM – wyjątek po obsłużeniu pozostałych urządzeń, żeby kolejka ponowiła wiadomość (P1-3).</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FcmNotificationService {

    private final UserDeviceJpaRepository deviceRepository;
    private final FcmGateway gateway;
    private final NotificationRuleService ruleService;

    @Transactional
    public void send(PushPayload payload) {
        List<UserDeviceEntity> devices = deviceRepository.findAllByUserId(payload.recipientUserId());
        if (devices.isEmpty()) {
            log.info("Brak zarejestrowanego urządzenia, push pominięty: {}", payload.toLogString());
            return;
        }
        Map<String, String> data = data(payload);
        // Reguła użytkownika dla poziomu (P1-6): aplikacja pokazuje powiadomienie z tym dźwiękiem i wibracją.
        if (payload.priority() != null) {
            data.putAll(ruleService.ruleFor(payload.recipientUserId(), payload.priority()).toPushData());
        }
        boolean urgent = urgent(payload.priority());
        RuntimeException temporaryFailure = null;

        for (UserDeviceEntity device : devices) {
            try {
                FcmGateway.Result result = gateway.send(device.getFcmToken(), data, urgent);
                switch (result) {
                    case SENT -> log.info("Wysłano FCM na urządzenie {}: {}", device.getId(), payload.toLogString());
                    case DRY_RUN -> log.info("[FCM DRY-RUN] urządzenie {}: {}", device.getId(), payload.toLogString());
                    case INVALID_TOKEN -> {
                        log.info("Nieaktualny token FCM urządzenia {} – usunięty", device.getId());
                        deviceRepository.delete(device);
                    }
                }
            } catch (FcmGateway.FcmTemporaryException e) {
                log.warn("Chwilowy błąd FCM, urządzenie {}: {} – {}", device.getId(), payload.toLogString(), e.getMessage());
                temporaryFailure = e;
            }
        }
        if (temporaryFailure != null) {
            throw temporaryFailure;
        }
    }

    /**
     * Pola {@link PushPayload} jako napisy (FCM przyjmuje w {@code data} tylko napisy); puste pomijane.
     * {@code channelId} mówi aplikacji, na którym kanale Androida pokazać powiadomienie (dźwięk, wibracja, DND).
     */
    public static Map<String, String> data(PushPayload payload) {
        Map<String, String> data = new LinkedHashMap<>();
        put(data, "kind", payload.kind());
        put(data, "priority", payload.priority());
        put(data, "channelId", channelFor(payload.priority()));
        put(data, "messageId", payload.messageId());
        put(data, "eventType", payload.eventType());
        put(data, "reminderId", payload.reminderId());
        put(data, "messageCount", payload.messageCount());
        put(data, "missedCallCount", payload.missedCallCount());
        put(data, "firstEventAt", payload.firstEventAt());
        put(data, "reminderNumber", payload.reminderNumber());
        return data;
    }

    /** Kanał Androida per poziom (READAI §8.1): callback_critical, callback_high, callback_medium, callback_low. */
    public static String channelFor(PriorityLevel priority) {
        return priority == null ? null : "callback_" + priority.name().toLowerCase(Locale.ROOT);
    }

    private static void put(Map<String, String> data, String key, Object value) {
        if (value != null) {
            data.put(key, value.toString());
        }
    }

    /** CRITICAL i HIGH muszą obudzić telefon (FCM „high priority”); reszta może poczekać. */
    private static boolean urgent(PriorityLevel priority) {
        return priority == PriorityLevel.CRITICAL || priority == PriorityLevel.HIGH;
    }
}