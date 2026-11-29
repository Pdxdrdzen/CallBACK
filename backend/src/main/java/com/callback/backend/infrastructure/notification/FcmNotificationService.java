package com.callback.backend.infrastructure.notification;

import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.Notification;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class FcmNotificationService {

    public void sendPushNotification(String userId, String fcmToken, String priority, String sender, String content) {
        if (FirebaseApp.getApps().isEmpty() || fcmToken == null || fcmToken.isBlank()) {
            log.info("[FCM DRY-RUN] Wysyłka Push -> userId={}, priority={}, nadawca='{}', treść='{}'",
                    userId, priority, sender, content);
            return;
        }

        AndroidConfig.Priority androidPriority = "CRITICAL".equalsIgnoreCase(priority)
                ? AndroidConfig.Priority.HIGH
                : AndroidConfig.Priority.NORMAL;

        Message message = Message.builder()
                .setToken(fcmToken)
                .setNotification(Notification.builder()
                        .setTitle("[" + priority + "] Wiadomość od: " + sender)
                        .setBody(content)
                        .build())
                .putData("priority", priority)
                .putData("sender", sender)
                .setAndroidConfig(AndroidConfig.builder()
                        .setPriority(androidPriority)
                        .build())
                .build();

        try {
            String responseId = FirebaseMessaging.getInstance().send(message);
            log.info("Wysłano powiadomienie FCM (messageId={}) do userId={}", responseId, userId);
        } catch (Exception e) {
            log.error("Nie udało się wysłać FCM do userId={}: {}", userId, e.getMessage());
            throw new RuntimeException("Błąd wysyłki FCM", e);
        }
    }
}