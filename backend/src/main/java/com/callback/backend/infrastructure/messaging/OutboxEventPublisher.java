package com.callback.backend.infrastructure.messaging;

import com.callback.backend.config.RabbitMQConfig;
import com.callback.backend.infrastructure.persistence.entity.OutboxEventEntity;
import com.callback.backend.infrastructure.persistence.repository.OutboxEventJpaRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxEventPublisher {

    private final OutboxEventJpaRepository outboxRepository;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    @Scheduled(fixedDelay = 500)
    @Transactional
    public void publishPendingEvents() {
        List<OutboxEventEntity> events = outboxRepository.findUnprocessedBatch(PageRequest.of(0, 50));

        for (OutboxEventEntity event : events) {
            try {
                JsonNode payloadNode = objectMapper.readTree(event.getPayload());
                String priority = payloadNode.path("priority").asText("LOW");
                String routingKey = resolveRoutingKey(priority);

                CorrelationData correlationData = new CorrelationData(event.getId().toString());
                rabbitTemplate.convertAndSend(
                        RabbitMQConfig.DIRECT_EXCHANGE,
                        routingKey,
                        payloadNode,
                        correlationData
                );

                CorrelationData.Confirm confirm = correlationData.getFuture().get(5, TimeUnit.SECONDS);
                if (confirm != null && confirm.isAck()) {
                    event.setProcessed(true);
                } else {
                    log.warn("Broker odrzucił zdarzenie Outbox id={}", event.getId());
                }
            } catch (Exception e) {
                log.error("Błąd publikacji zdarzenia Outbox id={}: {}", event.getId(), e.getMessage());
            }
        }
    }

    private String resolveRoutingKey(String priority) {
        return switch (priority) {
            case "CRITICAL" -> RabbitMQConfig.ROUTING_CRITICAL;
            case "HIGH" -> RabbitMQConfig.ROUTING_HIGH;
            default -> RabbitMQConfig.ROUTING_STANDARD;
        };
    }
}