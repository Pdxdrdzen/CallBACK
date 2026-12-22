package com.callback.backend.infrastructure.messaging;

import com.callback.backend.TestPhones;
import com.callback.backend.application.push.PushPayload;
import com.callback.backend.infrastructure.notification.FcmNotificationService;
import com.callback.backend.infrastructure.persistence.entity.OutboxEventEntity;
import com.callback.backend.infrastructure.persistence.repository.OutboxEventJpaRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P1-4 i P2-7: push niesie tylko identyfikatory i poziom, a treść SMS-a i numer nadawcy nie trafiają
 * ani do Outbox (broker, FCM), ani do logów konsumenta.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class PushPayloadPrivacyTest {

    private static final String SECRET = "kod do sejfu 4711";
    private static final String SENDER = "+48600700800";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private OutboxEventJpaRepository outboxRepository;
    @Autowired private NotificationQueueConsumer consumer;
    @Autowired private FcmNotificationService fcmNotificationService;

    @MockitoBean
    private OutboxEventPublisher outboxEventPublisher;

    @Test
    void outboxPayloadAndConsumerLogsHaveNoContentNorSender(CapturedOutput output) throws Exception {
        String token = register();
        mockMvc.perform(post("/api/v1/contacts").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Babcia\",\"phoneNumber\":\"%s\",\"priorityRole\":\"CRITICAL\"}".formatted(SENDER)))
                .andExpect(status().isCreated());
        UUID eventId = UUID.randomUUID();
        mockMvc.perform(post("/api/v1/ingestion/events").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventId\":\"%s\",\"type\":\"SMS\",\"sender\":\"%s\",\"content\":\"%s\",\"occurredAt\":\"%s\"}"
                                .formatted(eventId, SENDER, SECRET, OffsetDateTime.now())))
                .andExpect(status().isOk());

        OutboxEventEntity outbox = outboxRepository.findAll().stream()
                .filter(e -> "INCOMING_MESSAGE".equals(e.getAggregateType()))
                .reduce((a, b) -> b).orElseThrow();
        JsonNode payload = objectMapper.readTree(outbox.getPayload());

        assertThat(payload.get("kind").asText()).isEqualTo("EVENT");
        assertThat(payload.get("priority").asText()).isEqualTo("CRITICAL");
        assertThat(payload.get("eventType").asText()).isEqualTo("SMS");
        assertThat(payload.get("messageId").asText()).isEqualTo(outbox.getAggregateId());
        assertThat(outbox.getPayload()).doesNotContain("4711", "sejfu", "600700800");

        consumer.processMessage(payload, "CRITICAL");

        assertThat(output.getAll()).contains("push pominięty: EVENT messageId=" + outbox.getAggregateId());
        assertThat(output.getAll()).doesNotContain("4711", "sejfu", "600700800", "Nieznany");
    }

    @Test
    void fcmDataHasOnlyIdentifiersAndLevel() {
        PushPayload reminder = PushPayload.reminder(UUID.randomUUID(), com.callback.backend.domain.model.PriorityLevel.HIGH,
                UUID.randomUUID(), 2, 1, OffsetDateTime.parse("2026-12-12T10:00:00Z"), 3);

        var data = FcmNotificationService.data(reminder);

        assertThat(data).containsOnlyKeys("kind", "priority", "channelId", "reminderId", "messageCount", "missedCallCount",
                "firstEventAt", "reminderNumber");
        assertThat(data.get("kind")).isEqualTo("REMINDER");
        assertThat(data.get("missedCallCount")).isEqualTo("1");
    }

    private String register() throws Exception {
        String body = mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s@test.pl\",\"password\":\"Haslo12345!\",\"verificationToken\":\"%s\"}".formatted(UUID.randomUUID(), TestPhones.verifiedToken(mockMvc))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + objectMapper.readTree(body).get("accessToken").asText();
    }
}