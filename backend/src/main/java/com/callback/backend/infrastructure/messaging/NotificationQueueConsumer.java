package com.callback.backend.infrastructure.messaging;

import com.callback.backend.config.RabbitMQConfig;
import com.callback.backend.infrastructure.notification.FcmNotificationService;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationQueueConsumer {

    private final FcmNotificationService fcmNotificationService;

    @RabbitListener(queues = RabbitMQConfig.QUEUE_CRITICAL, concurrency = "2-4")
    public void handleCriticalMessage(JsonNode payload) {
        processMessage(payload, "CRITICAL");
    }

    @RabbitListener(queues = RabbitMQConfig.QUEUE_HIGH)
    public void handleHighMessage(JsonNode payload) {
        processMessage(payload, "HIGH");
    }

    @RabbitListener(queues = RabbitMQConfig.QUEUE_STANDARD)
    public void handleStandardMessage(JsonNode payload) {
        processMessage(payload, "STANDARD");
    }

    private void processMessage(JsonNode payload, String queueLevel) {
        String userId = payload.path("recipientUserId").asText(payload.path("userId").asText("unknown"));
        String priority = payload.path("priority").asText(queueLevel);
        String sender = payload.path("senderIdentifier").asText(payload.path("sender").asText("Nieznany"));
        String content = payload.path("sanitizedContent").asText(payload.path("content").asText(""));

        log.info("Odebrano zdarzenie z kolejki [{}]: userId={}, nadawca={}", queueLevel, userId, sender);

        // Docelowo tutaj pobierzemy tokeny urządzeń użytkownika z bazy (tabela user_devices)
        String mockDeviceToken = null;
        fcmNotificationService.sendPushNotification(userId, mockDeviceToken, priority, sender, content);
    }
}