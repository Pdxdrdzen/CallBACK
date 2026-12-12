package com.callback.backend.infrastructure.messaging;

import com.callback.backend.application.push.PushPayload;
import com.callback.backend.config.RabbitMQConfig;
import com.callback.backend.infrastructure.notification.FcmNotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Odbiera wiadomości z kolejek priorytetów i przekazuje je do FCM. Wiadomość to {@link PushPayload}:
 * same identyfikatory i poziom, bez nadawcy i treści (P1-4), więc w logach też ich nie ma (P2-7).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationQueueConsumer {

    private final FcmNotificationService fcmNotificationService;
    private final ObjectMapper objectMapper;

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

    void processMessage(JsonNode json, String queueLevel) {
        PushPayload payload = objectMapper.treeToValue(json, PushPayload.class);
        log.info("Odebrano z kolejki [{}]: {}", queueLevel, payload.toLogString());
        fcmNotificationService.send(payload);
    }
}