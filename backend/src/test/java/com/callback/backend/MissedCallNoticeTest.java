package com.callback.backend;

import com.callback.backend.infrastructure.messaging.OutboxEventPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P1-14 (READAI §9): SMS operatora „Numer … dzwonil do Ciebie …” z numerem dzwoniącego jako nadawcą
 * jest dołączany do nieodebranego połączenia – jedno połączenie od babci = jedno zdarzenie CRITICAL, nie trzy.
 */
@SpringBootTest
@AutoConfigureMockMvc
class MissedCallNoticeTest {

    private static final String BABCIA = "+48600200300";
    private static final String RODZICE = "+48600200301";
    private static final String NOTICE = "Numer 600200300 dzwonil do Ciebie 1 raz(y), ale nie nagral wiadomosci.";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @MockitoBean
    private OutboxEventPublisher outboxEventPublisher;

    private String token;
    private final OffsetDateTime t = OffsetDateTime.now(ZoneOffset.UTC);

    @BeforeEach
    void setUp() throws Exception {
        String body = perform(post("/api/v1/auth/register"), null,
                "{\"email\":\"%s@test.pl\",\"password\":\"Haslo12345!\",\"verificationToken\":\"%s\"}".formatted(UUID.randomUUID(), TestPhones.verifiedToken(mockMvc)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        token = "Bearer " + objectMapper.readTree(body).get("accessToken").asText();
        perform(post("/api/v1/contacts"), token, "{\"name\":\"Babcia\",\"phoneNumber\":\"%s\",\"priorityRole\":\"CRITICAL\"}".formatted(BABCIA))
                .andExpect(status().isCreated());
        perform(post("/api/v1/contacts"), token, "{\"name\":\"Rodzice\",\"phoneNumber\":\"%s\",\"priorityRole\":\"MEDIUM\"}".formatted(RODZICE))
                .andExpect(status().isCreated());
        perform(post("/api/v1/keywords/create"), token, "{\"keyword\":\"pomocy\",\"level\":\"HIGHEST\"}")
                .andExpect(status().isCreated());
    }

    @Test
    void operatorSmsAfterMissedCallIsMergedIntoTheCall() throws Exception {
        JsonNode call = event("MISSED_CALL", BABCIA, null, t);
        assertThat(call.get("status").asText()).isEqualTo("PROCESSED");

        JsonNode sms = event("SMS", BABCIA, NOTICE, t.plusSeconds(40));

        assertThat(sms.get("status").asText()).isEqualTo("MERGED");
        assertThat(sms.get("missedCallNotice").asBoolean()).isTrue();
        assertThat(sms.get("mergedIntoEventId").asText()).isEqualTo(call.get("eventId").asText());
        assertThat(sms.get("priority").asText()).isEqualTo("CRITICAL");
        JsonNode reminder = onlyReminder();
        assertThat(reminder.get("missedCallCount").asInt()).isEqualTo(1);
        assertThat(reminder.get("messageCount").asInt()).isZero();
    }

    @Test
    void twoOperatorSmsesAfterOneCallGiveOneEvent() throws Exception {
        // W teście na telefonie operator wysłał 2 SMS-y po jednym połączeniu.
        event("MISSED_CALL", BABCIA, null, t);
        assertThat(event("SMS", "600200300", NOTICE, t.plusSeconds(30)).get("status").asText()).isEqualTo("MERGED");
        assertThat(event("SMS", BABCIA, NOTICE, t.plusSeconds(35)).get("status").asText()).isEqualTo("MERGED");

        JsonNode reminder = onlyReminder();
        assertThat(reminder.get("missedCallCount").asInt()).isEqualTo(1);
        assertThat(reminder.get("messageCount").asInt()).isZero();
    }

    @Test
    void orderDoesNotMatterOperatorSmsFirstThenCall() throws Exception {
        JsonNode sms = event("SMS", BABCIA, NOTICE, t.plusSeconds(20));
        assertThat(sms.get("status").asText()).isEqualTo("PROCESSED");
        assertThat(sms.get("missedCallNotice").asBoolean()).isTrue();
        assertThat(sms.get("priority").asText()).isEqualTo("CRITICAL");

        JsonNode call = event("MISSED_CALL", BABCIA, null, t);

        assertThat(call.get("status").asText()).isEqualTo("MERGED");
        assertThat(call.get("mergedIntoEventId").asText()).isEqualTo(sms.get("eventId").asText());
        assertThat(onlyReminder().get("missedCallCount").asInt()).isEqualTo(1);
    }

    @Test
    void operatorSmsWithoutRecordedCallCountsAsMissedCall() throws Exception {
        // Np. telefon był wyłączony: o połączeniu wiemy tylko z SMS-a operatora.
        JsonNode sms = event("SMS", BABCIA, NOTICE, t);

        assertThat(sms.get("status").asText()).isEqualTo("PROCESSED");
        assertThat(sms.get("priority").asText()).isEqualTo("CRITICAL");
        JsonNode reminder = onlyReminder();
        assertThat(reminder.get("missedCallCount").asInt()).isEqualTo(1);
        assertThat(reminder.get("messageCount").asInt()).isZero();
    }

    @Test
    void operatorSmsOutsideTheWindowIsNotMerged() throws Exception {
        event("MISSED_CALL", BABCIA, null, t);

        JsonNode sms = event("SMS", BABCIA, NOTICE, t.plusMinutes(5));

        assertThat(sms.get("status").asText()).isEqualTo("PROCESSED");
        assertThat(onlyReminder().get("missedCallCount").asInt()).isEqualTo(2);
    }

    @Test
    void twoRealMissedCallsAreNotMerged() throws Exception {
        event("MISSED_CALL", BABCIA, null, t);
        JsonNode second = event("MISSED_CALL", BABCIA, null, t.plusMinutes(1));

        assertThat(second.get("status").asText()).isEqualTo("PROCESSED");
        assertThat(onlyReminder().get("missedCallCount").asInt()).isEqualTo(2);
    }

    @Test
    void operatorSmsAboutAnotherCallerIsNotMerged() throws Exception {
        event("MISSED_CALL", RODZICE, null, t);

        JsonNode sms = event("SMS", BABCIA, NOTICE, t.plusSeconds(30));

        assertThat(sms.get("status").asText()).isEqualTo("PROCESSED");
    }

    @Test
    void ordinarySmsFromFamilyKeepsKeywords() throws Exception {
        // „dzwoniłam” bez numeru nadawcy to zwykła wiadomość: słowa kluczowe działają (25 + 55).
        JsonNode sms = event("SMS", RODZICE, "dzwoniłam do ciebie, POMOCY", t);

        assertThat(sms.get("missedCallNotice").asBoolean()).isFalse();
        assertThat(sms.get("priority").asText()).isEqualTo("CRITICAL");
        assertThat(sms.get("score").asInt()).isEqualTo(80);
    }

    @Test
    void operatorTemplateDoesNotTriggerKeywords() throws Exception {
        // Szablon operatora to nie słowa nadawcy – liczy się tylko rola (MEDIUM, 25).
        JsonNode sms = event("SMS", RODZICE, "Numer 600200301 dzwonil do Ciebie, pomocy", t);

        assertThat(sms.get("missedCallNotice").asBoolean()).isTrue();
        assertThat(sms.get("score").asInt()).isEqualTo(25);
    }

    @Test
    void resendingMergedSmsIsDuplicateWithTheSameResult() throws Exception {
        event("MISSED_CALL", BABCIA, null, t);
        String eventId = UUID.randomUUID().toString();
        event(eventId, "SMS", BABCIA, NOTICE, t.plusSeconds(30));

        JsonNode again = event(eventId, "SMS", BABCIA, NOTICE, t.plusSeconds(30));

        assertThat(again.get("status").asText()).isEqualTo("DUPLICATE");
        assertThat(again.get("priority").asText()).isEqualTo("CRITICAL");
        assertThat(again.get("mergedIntoEventId").isNull()).isFalse();
    }

    // ---------- pomocnicze ----------

    private JsonNode event(String type, String sender, String content, OffsetDateTime occurredAt) throws Exception {
        return event(UUID.randomUUID().toString(), type, sender, content, occurredAt);
    }

    private JsonNode event(String eventId, String type, String sender, String content, OffsetDateTime occurredAt) throws Exception {
        String contentJson = content == null ? "null" : objectMapper.writeValueAsString(content);
        String body = perform(post("/api/v1/ingestion/events"), token,
                "{\"eventId\":\"%s\",\"type\":\"%s\",\"sender\":\"%s\",\"content\":%s,\"occurredAt\":\"%s\"}"
                        .formatted(eventId, type, sender, contentJson, occurredAt))
                .andExpect(status().is2xxSuccessful())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body);
    }

    private JsonNode onlyReminder() throws Exception {
        String body = mockMvc.perform(get("/api/v1/reminders").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get(0);
    }

    private ResultActions perform(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
                                  String auth, String body) throws Exception {
        if (auth != null) {
            request.header("Authorization", auth);
        }
        return mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body));
    }
}