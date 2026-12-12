package com.callback.backend.infrastructure.messaging;

import com.callback.backend.config.RabbitMQConfig;
import com.callback.backend.infrastructure.persistence.entity.OutboxEventEntity;
import com.callback.backend.infrastructure.persistence.repository.OutboxEventJpaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * P1-3: Outbox oznacza wpis jako wysłany tylko po potwierdzeniu brokera i tylko gdy wiadomość trafiła
 * do kolejki; wysyła całą paczkę przed czekaniem na potwierdzenia.
 */
class OutboxEventPublisherTest {

    private final OutboxEventJpaRepository repository = mock(OutboxEventJpaRepository.class);
    private final RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
    private final ObjectMapper objectMapper = JsonMapper.builder().build();
    private final OutboxEventPublisher publisher = new OutboxEventPublisher(repository, rabbitTemplate, objectMapper);

    private final List<CorrelationData> sent = new ArrayList<>();

    @BeforeEach
    void captureSends() {
        doAnswer(invocation -> {
            sent.add(invocation.getArgument(3));
            return null;
        }).when(rabbitTemplate).convertAndSend(anyString(), anyString(), any(Object.class), any(CorrelationData.class));
    }

    @Test
    void ackedEventIsMarkedProcessedAndRoutedByPriority() {
        OutboxEventEntity event = event("CRITICAL");
        when(repository.findUnprocessedBatch(any())).thenReturn(List.of(event));
        confirmAllWhenSent(true);

        publisher.publishPendingEvents();

        assertThat(event.getProcessed()).isTrue();
        verify(rabbitTemplate).convertAndSend(eq(RabbitMQConfig.DIRECT_EXCHANGE), eq(RabbitMQConfig.ROUTING_CRITICAL),
                any(Object.class), any(CorrelationData.class));
    }

    @Test
    void nackedEventStaysForNextRun() {
        OutboxEventEntity event = event("HIGH");
        when(repository.findUnprocessedBatch(any())).thenReturn(List.of(event));
        confirmAllWhenSent(false);

        publisher.publishPendingEvents();

        assertThat(event.getProcessed()).isFalse();
    }

    @Test
    void returnedMessageIsNotMarkedProcessedEvenThoughBrokerAcked() {
        // Broker potwierdza przyjęcie także wiadomości, której nie mógł nigdzie dostarczyć (mandatory → return).
        OutboxEventEntity event = event("CRITICAL");
        when(repository.findUnprocessedBatch(any())).thenReturn(List.of(event));
        doAnswer(invocation -> {
            CorrelationData correlation = invocation.getArgument(3);
            correlation.setReturned(new ReturnedMessage(new Message(new byte[0], new MessageProperties()),
                    312, "NO_ROUTE", RabbitMQConfig.DIRECT_EXCHANGE, "priority.critical"));
            correlation.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbitTemplate).convertAndSend(anyString(), anyString(), any(Object.class), any(CorrelationData.class));

        publisher.publishPendingEvents();

        assertThat(event.getProcessed()).isFalse();
    }

    @Test
    void wholeBatchIsSentBeforeWaitingAndLateConfirmsAreHandled() {
        OutboxEventEntity first = event("CRITICAL");
        OutboxEventEntity second = event("LOW");
        when(repository.findUnprocessedBatch(any())).thenReturn(List.of(first, second));

        // Potwierdzenia przychodzą dopiero, gdy obie wiadomości są wysłane – przy czekaniu po każdej
        // wiadomości pierwsza czekałaby na swoje potwierdzenie do limitu czasu.
        doAnswer(invocation -> {
            sent.add(invocation.getArgument(3));
            if (sent.size() == 2) {
                sent.forEach(c -> c.getFuture().complete(new CorrelationData.Confirm(true, null)));
            }
            return null;
        }).when(rabbitTemplate).convertAndSend(anyString(), anyString(), any(Object.class), any(CorrelationData.class));

        long start = System.nanoTime();
        publisher.publishPendingEvents();
        long millis = (System.nanoTime() - start) / 1_000_000;

        assertThat(first.getProcessed()).isTrue();
        assertThat(second.getProcessed()).isTrue();
        assertThat(millis).isLessThan(2000);
    }

    @Test
    void missingConfirmLeavesEventForNextRun() {
        OutboxEventEntity confirmed = event("CRITICAL");
        OutboxEventEntity silent = event("HIGH");
        when(repository.findUnprocessedBatch(any())).thenReturn(List.of(confirmed, silent));
        doAnswer(invocation -> {
            CorrelationData correlation = invocation.getArgument(3);
            if (correlation.getId().equals(confirmed.getId().toString())) {
                correlation.getFuture().complete(new CorrelationData.Confirm(true, null));
            }
            return null;
        }).when(rabbitTemplate).convertAndSend(anyString(), anyString(), any(Object.class), any(CorrelationData.class));

        publisher.publishPendingEvents();

        assertThat(confirmed.getProcessed()).isTrue();
        assertThat(silent.getProcessed()).isFalse();
    }

    private void confirmAllWhenSent(boolean ack) {
        doAnswer(invocation -> {
            CorrelationData correlation = invocation.getArgument(3);
            correlation.getFuture().complete(new CorrelationData.Confirm(ack, ack ? null : "nack"));
            return null;
        }).when(rabbitTemplate).convertAndSend(anyString(), anyString(), any(Object.class), any(CorrelationData.class));
    }

    private static OutboxEventEntity event(String priority) {
        OutboxEventEntity event = OutboxEventEntity.builder()
                .aggregateType("INCOMING_MESSAGE")
                .aggregateId(UUID.randomUUID().toString())
                .eventType("MESSAGE_RECEIVED")
                .payload("{\"kind\":\"EVENT\",\"priority\":\"%s\"}".formatted(priority))
                .processed(false)
                .build();
        event.setId(UUID.randomUUID());
        return event;
    }
}