package com.callback.backend.infrastructure.messaging;

import com.callback.backend.config.RabbitMQConfig;
import com.callback.backend.infrastructure.persistence.entity.OutboxEventEntity;
import com.callback.backend.infrastructure.persistence.repository.OutboxEventJpaRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Transactional Outbox: co 0,5 s publikuje niewysłane wpisy do RabbitMQ i oznacza je jako wysłane dopiero
 * po potwierdzeniu brokera.
 *
 * <p>P1-3: najpierw wysyła całą paczkę, a dopiero potem czeka na potwierdzenia (łącznie najwyżej
 * {@link #CONFIRM_TIMEOUT_SECONDS} s). Wcześniej czekał do 5 s na każde zdarzenie po kolei, trzymając
 * blokady wierszy – 50 zdarzeń mogło zająć ponad 4 minuty. Wiadomość zwrócona przez brokera (brak kolejki
 * dla klucza) nie jest oznaczana jako wysłana, choć broker potwierdza jej przyjęcie.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxEventPublisher {

    static final int BATCH_SIZE = 50;
    static final long CONFIRM_TIMEOUT_SECONDS = 5;

    private final OutboxEventJpaRepository outboxRepository;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    private record Pending(OutboxEventEntity event, CorrelationData correlation) {
    }

    @Scheduled(fixedDelay = 500)
    @Transactional
    public void publishPendingEvents() {
        List<OutboxEventEntity> events = outboxRepository.findUnprocessedBatch(PageRequest.of(0, BATCH_SIZE));
        if (events.isEmpty()) {
            return;
        }

        List<Pending> pending = new ArrayList<>();
        for (OutboxEventEntity event : events) {
            try {
                JsonNode payload = objectMapper.readTree(event.getPayload());
                CorrelationData correlation = new CorrelationData(event.getId().toString());
                rabbitTemplate.convertAndSend(RabbitMQConfig.DIRECT_EXCHANGE,
                        routingKey(payload.path("priority").asText("LOW")), payload, correlation);
                pending.add(new Pending(event, correlation));
            } catch (Exception e) {
                log.error("Błąd publikacji zdarzenia Outbox id={}: {}", event.getId(), e.getMessage());
            }
        }

        awaitConfirms(pending);
    }

    private void awaitConfirms(List<Pending> pending) {
        CompletableFuture<?>[] futures = pending.stream()
                .map(p -> p.correlation().getFuture())
                .toArray(CompletableFuture[]::new);
        try {
            CompletableFuture.allOf(futures).get(CONFIRM_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("Nie wszystkie potwierdzenia brokera przyszły w {} s – brakujące zdarzenia pójdą w kolejnym przebiegu",
                    CONFIRM_TIMEOUT_SECONDS);
        }

        for (Pending p : pending) {
            CompletableFuture<CorrelationData.Confirm> future = p.correlation().getFuture();
            if (!future.isDone() || future.isCompletedExceptionally()) {
                continue;
            }
            CorrelationData.Confirm confirm = future.join();
            if (confirm == null || !confirm.ack()) {
                log.warn("Broker odrzucił zdarzenie Outbox id={}: {}", p.event().getId(),
                        confirm == null ? "brak potwierdzenia" : confirm.reason());
            } else if (p.correlation().getReturned() != null) {
                log.error("Zdarzenie Outbox id={} nie trafiło do żadnej kolejki – zostaje do ponowienia", p.event().getId());
            } else {
                p.event().setProcessed(true);
            }
        }
    }

    static String routingKey(String priority) {
        return switch (priority) {
            case "CRITICAL" -> RabbitMQConfig.ROUTING_CRITICAL;
            case "HIGH" -> RabbitMQConfig.ROUTING_HIGH;
            default -> RabbitMQConfig.ROUTING_STANDARD;
        };
    }
}