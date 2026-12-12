package com.callback.backend.infrastructure.notification;

import com.callback.backend.application.push.PushPayload;
import com.callback.backend.domain.model.PriorityLevel;
import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.Message;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Wysyłka pusha przez FCM. Push jest wiadomością z samymi danymi ({@code data}), bez tytułu i treści:
 * aplikacja sama buduje tekst („Babcia dzwoniła 35 minut temu”) po pobraniu szczegółów z serwera (READAI §8.2, §10).
 * W logach są tylko identyfikatory (P2-7).
 */
@Slf4j
@Service
public class FcmNotificationService {

    /** Token urządzenia pojawi się w P1-5 (tabela user_devices); do tego czasu tryb symulacji. */
    public void send(PushPayload payload) {
        send(payload, null);
    }

    public void send(PushPayload payload, String fcmToken) {
        if (FirebaseApp.getApps().isEmpty() || fcmToken == null || fcmToken.isBlank()) {
            log.info("[FCM DRY-RUN] {}", payload.toLogString());
            return;
        }

        Message message = Message.builder()
                .setToken(fcmToken)
                .putAllData(data(payload))
                .setAndroidConfig(AndroidConfig.builder()
                        .setPriority(urgent(payload.priority()) ? AndroidConfig.Priority.HIGH : AndroidConfig.Priority.NORMAL)
                        .build())
                .build();

        try {
            String responseId = FirebaseMessaging.getInstance().send(message);
            log.info("Wysłano FCM (id={}): {}", responseId, payload.toLogString());
        } catch (Exception e) {
            log.error("Nie udało się wysłać FCM: {} – {}", payload.toLogString(), e.getMessage());
            throw new RuntimeException("Błąd wysyłki FCM", e);
        }
    }

    /** Pola {@link PushPayload} jako napisy (FCM przyjmuje w {@code data} tylko napisy); puste pomijane. */
    public static Map<String, String> data(PushPayload payload) {
        Map<String, String> data = new LinkedHashMap<>();
        put(data, "kind", payload.kind());
        put(data, "priority", payload.priority());
        put(data, "messageId", payload.messageId());
        put(data, "eventType", payload.eventType());
        put(data, "reminderId", payload.reminderId());
        put(data, "messageCount", payload.messageCount());
        put(data, "missedCallCount", payload.missedCallCount());
        put(data, "firstEventAt", payload.firstEventAt());
        put(data, "reminderNumber", payload.reminderNumber());
        return data;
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