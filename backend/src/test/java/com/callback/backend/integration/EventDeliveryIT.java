package com.callback.backend.integration;

import com.callback.backend.TestPhones;
import com.callback.backend.config.RabbitMQConfig;
import com.callback.backend.infrastructure.notification.FcmGateway;
import com.callback.backend.infrastructure.notification.FcmGateway.FcmTemporaryException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * P2-8: droga zdarzenia od API przez PostgreSQL (Outbox) i RabbitMQ do wysyłki pusha. Podmieniona jest tylko
 * bramka FCM, bo wymaga konta Firebase.
 */
@IntegrationTest
class EventDeliveryIT {

    private static final long DELIVERY_MS = 15_000;

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private RabbitTemplate rabbitTemplate;
    @Autowired private RabbitAdmin rabbitAdmin;
    @Autowired private RabbitMQContainer rabbitmq;

    @MockitoBean
    private FcmGateway fcmGateway;

    private String token;
    private String device;

    @BeforeEach
    void setUp() throws Exception {
        when(fcmGateway.send(any(), any(), anyBoolean())).thenReturn(FcmGateway.Result.SENT);
        rabbitAdmin.purgeQueue(RabbitMQConfig.QUEUE_DLQ);
        token = register();
        device = "device-" + UUID.randomUUID();
        call(201, post("/api/v1/contacts"), "{\"name\":\"Babcia\",\"phoneNumber\":\"600200300\",\"priorityRole\":\"CRITICAL\"}");
        call(201, post("/api/v1/contacts"), "{\"name\":\"Szef\",\"phoneNumber\":\"600200301\",\"priorityRole\":\"HIGH\"}");
        call(201, post("/api/v1/contacts"), "{\"name\":\"Marek\",\"phoneNumber\":\"600200302\",\"priorityRole\":\"MEDIUM\"}");
        registerDevice();
    }

    @ParameterizedTest
    @CsvSource({"600200300,CRITICAL,true", "600200301,HIGH,true", "600200302,MEDIUM,false"})
    void eventGoesFromApiThroughDatabaseAndBrokerToPush(String sender, String priority, boolean urgent) throws Exception {
        JsonNode result = sendEvent(UUID.randomUUID(), sender);

        assertThat(result.get("priority").asText()).isEqualTo(priority);
        String messageId = messageId(result);
        verify(fcmGateway, timeout(DELIVERY_MS)).send(eq(device), argThat(data ->
                priority.equals(data.get("priority")) && messageId.equals(data.get("messageId"))), eq(urgent));
        awaitOutboxProcessed(messageId);
    }

    @Test
    void brokerOutageDelaysPushButLosesNothing() throws Exception {
        rabbitmqctl("stop_app");
        String messageId;
        try {
            JsonNode result = sendEvent(UUID.randomUUID(), "600200300");

            assertThat(result.get("status").asText()).isEqualTo("PROCESSED");
            messageId = messageId(result);
            verify(fcmGateway, after(3_000).never()).send(eq(device), any(), anyBoolean());
            assertThat(outboxProcessed(messageId)).isFalse();
        } finally {
            rabbitmqctl("start_app");
        }

        verify(fcmGateway, timeout(60_000)).send(eq(device),
                argThat(data -> messageId.equals(data.get("messageId"))), eq(true));
        awaitOutboxProcessed(messageId);
    }

    @Test
    void temporaryPushFailureIsRetried() throws Exception {
        when(fcmGateway.send(eq(device), any(), anyBoolean()))
                .thenThrow(new FcmTemporaryException("chwilowy błąd", null))
                .thenReturn(FcmGateway.Result.SENT);

        sendEvent(UUID.randomUUID(), "600200300");

        verify(fcmGateway, timeout(DELIVERY_MS).times(2)).send(eq(device), any(), eq(true));
        assertThat(dlqCount()).isZero();
    }

    @Test
    void messageThatKeepsFailingEndsInDeadLetterQueue() throws Exception {
        when(fcmGateway.send(eq(device), any(), anyBoolean()))
                .thenThrow(new FcmTemporaryException("stały błąd", null));

        String messageId = messageId(sendEvent(UUID.randomUUID(), "600200300"));

        await().atMost(Duration.ofSeconds(30)).until(() -> dlqCount() == 1);
        verify(fcmGateway, times(4)).send(eq(device), any(), eq(true));
        Message dead = rabbitTemplate.receive(RabbitMQConfig.QUEUE_DLQ, 2_000);
        assertThat(dead).isNotNull();
        assertThat(objectMapper.readTree(new String(dead.getBody(), StandardCharsets.UTF_8)).get("messageId").asText())
                .isEqualTo(messageId);
    }

    @Test
    void sameEventSentInParallelIsStoredAndPushedOnce() throws Exception {
        UUID eventId = UUID.randomUUID();
        int senders = 8;
        CyclicBarrier start = new CyclicBarrier(senders);
        ExecutorService pool = Executors.newFixedThreadPool(senders);
        List<JsonNode> results;
        try {
            Callable<JsonNode> send = () -> {
                start.await();
                return sendEvent(eventId, "600200300");
            };
            List<Future<JsonNode>> futures = pool.invokeAll(Collections.nCopies(senders, send));
            results = new ArrayList<>();
            for (Future<JsonNode> future : futures) {
                results.add(future.get());
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(results).filteredOn(r -> "PROCESSED".equals(r.get("status").asText())).hasSize(1);
        assertThat(jdbc.queryForObject("select count(*) from incoming_messages where event_id = ?", Integer.class, eventId))
                .isEqualTo(1);
        verify(fcmGateway, after(3_000).times(1)).send(eq(device), any(), anyBoolean());
    }

    private JsonNode sendEvent(UUID eventId, String sender) throws Exception {
        return call(200, post("/api/v1/ingestion/events"),
                "{\"eventId\":\"%s\",\"type\":\"SMS\",\"sender\":\"%s\",\"content\":\"zadzwoń\",\"occurredAt\":\"%s\"}"
                        .formatted(eventId, sender, OffsetDateTime.now()));
    }

    private String messageId(JsonNode result) {
        return jdbc.queryForObject("select id from incoming_messages where event_id = ?", UUID.class,
                UUID.fromString(result.get("eventId").asText())).toString();
    }

    private void awaitOutboxProcessed(String messageId) {
        await().atMost(Duration.ofSeconds(10)).until(() -> outboxProcessed(messageId));
    }

    private boolean outboxProcessed(String messageId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "select processed from outbox_events where aggregate_type = 'INCOMING_MESSAGE' and aggregate_id = ?",
                Boolean.class, messageId));
    }

    private int dlqCount() {
        Object count = rabbitAdmin.getQueueProperties(RabbitMQConfig.QUEUE_DLQ).get(RabbitAdmin.QUEUE_MESSAGE_COUNT);
        return ((Number) count).intValue();
    }

    private void rabbitmqctl(String command) throws Exception {
        ExecResult result = rabbitmq.execInContainer("rabbitmqctl", command);
        assertThat(result.getExitCode()).as(result.getStderr()).isZero();
    }

    private String register() throws Exception {
        JsonNode body = call(200, post("/api/v1/auth/register"),
                "{\"email\":\"%s@test.pl\",\"password\":\"Haslo12345!\",\"verificationToken\":\"%s\"}"
                        .formatted(UUID.randomUUID(), TestPhones.verifiedToken(mockMvc)));
        return "Bearer " + body.get("accessToken").asText();
    }

    private void registerDevice() throws Exception {
        call(204, post("/api/v1/users/me/devices"), "{\"token\":\"%s\"}".formatted(device));
    }

    private JsonNode call(int expectedStatus, MockHttpServletRequestBuilder request, String json) throws Exception {
        if (token != null) {
            request.header("Authorization", token);
        }
        var response = mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(json))
                .andReturn().getResponse();
        String body = response.getContentAsString(StandardCharsets.UTF_8);
        assertThat(response.getStatus()).as(body).isEqualTo(expectedStatus);
        return body.isEmpty() ? null : objectMapper.readTree(body);
    }
}
