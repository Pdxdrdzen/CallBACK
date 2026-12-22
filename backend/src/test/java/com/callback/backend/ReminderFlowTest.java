package com.callback.backend;

import com.callback.backend.application.service.ReminderMonitor;
import com.callback.backend.domain.model.ReminderStatus;
import com.callback.backend.infrastructure.messaging.OutboxEventPublisher;
import com.callback.backend.infrastructure.persistence.entity.OutboxEventEntity;
import com.callback.backend.infrastructure.persistence.entity.ReminderEntity;
import com.callback.backend.infrastructure.persistence.repository.OutboxEventJpaRepository;
import com.callback.backend.infrastructure.persistence.repository.ReminderJpaRepository;
import com.callback.backend.infrastructure.persistence.repository.ReminderResponseJpaRepository;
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

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P1-2: przypomnienia według READAI §8 – otwieranie, grupowanie per osoba, odpowiedzi,
 * automatyczne zamykanie połączeniem i monitor (rytm, limit HIGH). Wszystko przez HTTP z prawdziwym tokenem.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ReminderFlowTest {

    private static final String BABCIA = "+48600200300";      // CRITICAL
    private static final String RODZICE = "+48600200301";     // MEDIUM
    private static final String SLABO_ZNANY = "+48600200302"; // LOW
    private static final String SZEF = "+48600200303";        // HIGH

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private ReminderJpaRepository reminderRepository;
    @Autowired private ReminderResponseJpaRepository responseRepository;
    @Autowired private OutboxEventJpaRepository outboxRepository;
    @Autowired private ReminderMonitor monitor;

    @MockitoBean
    private OutboxEventPublisher outboxEventPublisher;

    private String token;

    @BeforeEach
    void setUp() throws Exception {
        token = register();
        contact("Babcia", BABCIA, "CRITICAL");
        contact("Rodzice", RODZICE, "MEDIUM");
        contact("Słabo znany", SLABO_ZNANY, "LOW");
        contact("Szef", SZEF, "HIGH");
        perform(post("/api/v1/keywords/create"), token, "{\"keyword\":\"pomocy\",\"level\":\"HIGHEST\"}")
                .andExpect(status().isCreated());
    }

    // ---------- otwieranie i grupowanie ----------

    @Test
    void s1CriticalSmsOpensReminderEvery5Minutes() throws Exception {
        // Baza przechowuje mikrosekundy, więc porównujemy z czasem obciętym do mikrosekund.
        OffsetDateTime before = OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
        event("SMS", BABCIA, "ok", before);

        JsonNode reminder = onlyOpenReminder();
        assertThat(reminder.get("level").asText()).isEqualTo("CRITICAL");
        assertThat(reminder.get("contactName").asText()).isEqualTo("Babcia");
        assertThat(reminder.get("messageCount").asInt()).isEqualTo(1);
        assertThat(reminder.get("missedCallCount").asInt()).isZero();
        OffsetDateTime next = OffsetDateTime.parse(reminder.get("nextReminderAt").asText());
        assertThat(next).isBetween(before.plusMinutes(5), before.plusMinutes(6));
    }

    @Test
    void s4MediumEventHasNoReminder() throws Exception {
        event("SMS", RODZICE, "kupisz chleb?", OffsetDateTime.now());

        mockMvc.perform(get("/api/v1/reminders").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void s6HighReminderEvery30Minutes() throws Exception {
        // Baza przechowuje mikrosekundy, więc porównujemy z czasem obciętym do mikrosekund.
        OffsetDateTime before = OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
        event("SMS", SLABO_ZNANY, "POMOCY", before);

        JsonNode reminder = onlyOpenReminder();
        assertThat(reminder.get("level").asText()).isEqualTo("HIGH");
        OffsetDateTime next = OffsetDateTime.parse(reminder.get("nextReminderAt").asText());
        assertThat(next).isBetween(before.plusMinutes(30), before.plusMinutes(31));
    }

    @Test
    void eventsFromOnePersonAreGroupedIntoOneReminder() throws Exception {
        OffsetDateTime t = OffsetDateTime.now();
        event("SMS", BABCIA, "jesteś?", t);
        event("SMS", "600 200 300", "odezwij się", t.plusMinutes(1));
        event("MISSED_CALL", "0048600200300", null, t.plusMinutes(2));

        JsonNode reminder = onlyOpenReminder();
        assertThat(reminder.get("messageCount").asInt()).isEqualTo(2);
        assertThat(reminder.get("missedCallCount").asInt()).isEqualTo(1);
        assertThat(reminder.get("sender").asText()).isEqualTo(BABCIA);
    }

    @Test
    void reminderLevelIsTheHighestOfGroupedEvents() throws Exception {
        event("SMS", SZEF, "ok", OffsetDateTime.now());              // 50 -> HIGH
        assertThat(onlyOpenReminder().get("level").asText()).isEqualTo("HIGH");

        event("SMS", SZEF, "POMOCY", OffsetDateTime.now());          // 50 + 55 -> CRITICAL
        assertThat(onlyOpenReminder().get("level").asText()).isEqualTo("CRITICAL");

        event("SMS", SZEF, "ok", OffsetDateTime.now());              // HIGH nie obniża poziomu
        JsonNode reminder = onlyOpenReminder();
        assertThat(reminder.get("level").asText()).isEqualTo("CRITICAL");
        assertThat(reminder.get("messageCount").asInt()).isEqualTo(3);
    }

    // ---------- automatyczne zamykanie (§8.3) ----------

    @Test
    void s3AnsweredCallFromPersonClosesReminder() throws Exception {
        OffsetDateTime t = OffsetDateTime.now();
        event("MISSED_CALL", BABCIA, null, t);
        UUID id = UUID.fromString(onlyOpenReminder().get("id").asText());

        event("ANSWERED_CALL", "600200300", null, t.plusMinutes(3));

        assertNoOpenReminders();
        ReminderEntity closed = reminderRepository.findById(id).orElseThrow();
        assertThat(closed.getStatus()).isEqualTo(ReminderStatus.AUTO_CLOSED);
        assertThat(closed.getCloseReason()).isEqualTo("ANSWERED_CALL");
    }

    @Test
    void outgoingCallClosesReminderEvenIfNotAnswered() throws Exception {
        OffsetDateTime t = OffsetDateTime.now();
        event("SMS", RODZICE, "POMOCY", t);

        event("OUTGOING_CALL", "+48 600 200 301", null, t.plusMinutes(1));

        assertNoOpenReminders();
    }

    @Test
    void callFromBeforeTheFirstEventDoesNotCloseReminder() throws Exception {
        OffsetDateTime t = OffsetDateTime.now();
        event("SMS", BABCIA, "ok", t);

        // Zgłoszone później, ale wykonane przed SMS-em – to nie była reakcja na niego.
        event("OUTGOING_CALL", BABCIA, null, t.minusMinutes(10));

        onlyOpenReminder();
    }

    @Test
    void callToSomeoneElseDoesNotCloseReminder() throws Exception {
        OffsetDateTime t = OffsetDateTime.now();
        event("SMS", BABCIA, "ok", t);

        event("OUTGOING_CALL", RODZICE, null, t.plusMinutes(1));

        onlyOpenReminder();
    }

    // ---------- odpowiedzi użytkownika (§8.3) ----------

    @Test
    void noIsOnlyRecordedAndYesCloses() throws Exception {
        event("SMS", BABCIA, "ok", OffsetDateTime.now());
        String id = onlyOpenReminder().get("id").asText();

        answer(id, "NO")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"));
        onlyOpenReminder();

        answer(id, "YES")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACKNOWLEDGED"))
                .andExpect(jsonPath("$.nextReminderAt").doesNotExist());
        assertNoOpenReminders();

        assertThat(responseRepository.findAllByReminderIdOrderByRespondedAtAsc(UUID.fromString(id)))
                .extracting(r -> r.getResponse().name())
                .containsExactly("NO", "YES");
    }

    @Test
    void calledBackClosesMissedCallReminder() throws Exception {
        event("MISSED_CALL", BABCIA, null, OffsetDateTime.now());
        String id = onlyOpenReminder().get("id").asText();

        answer(id, "CALLED_BACK")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CALLED_BACK"));
        assertNoOpenReminders();
    }

    @Test
    void answeringClosedReminderChangesNothing() throws Exception {
        event("SMS", BABCIA, "ok", OffsetDateTime.now());
        String id = onlyOpenReminder().get("id").asText();
        answer(id, "YES").andExpect(status().isOk());

        // Kliknięcie w stare powiadomienie: bez błędu, bez nowego wpisu w historii.
        answer(id, "NO")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACKNOWLEDGED"));
        assertThat(responseRepository.findAllByReminderIdOrderByRespondedAtAsc(UUID.fromString(id))).hasSize(1);
    }

    @Test
    void newEventAfterClosingOpensNewReminder() throws Exception {
        event("SMS", BABCIA, "ok", OffsetDateTime.now());
        String first = onlyOpenReminder().get("id").asText();
        answer(first, "YES").andExpect(status().isOk());

        event("SMS", BABCIA, "znowu ja", OffsetDateTime.now());

        assertThat(onlyOpenReminder().get("id").asText()).isNotEqualTo(first);
    }

    @Test
    void someoneElsesReminderGives404() throws Exception {
        event("SMS", BABCIA, "ok", OffsetDateTime.now());
        String id = onlyOpenReminder().get("id").asText();
        String stranger = register();

        perform(post("/api/v1/reminders/" + id + "/answer"), stranger, "{\"answer\":\"YES\"}")
                .andExpect(status().isNotFound());
        onlyOpenReminder();
    }

    @Test
    void missingOrUnknownAnswerGives400() throws Exception {
        event("SMS", BABCIA, "ok", OffsetDateTime.now());
        String id = onlyOpenReminder().get("id").asText();

        perform(post("/api/v1/reminders/" + id + "/answer"), token, "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.answer").exists());
        perform(post("/api/v1/reminders/" + id + "/answer"), token, "{\"answer\":\"MOZE\"}")
                .andExpect(status().isBadRequest());
    }

    // ---------- monitor (§8.1, §8.5) ----------

    @Test
    void monitorSendsReminderThroughOutboxWithoutSmsContent() throws Exception {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        event("SMS", BABCIA, "tajna treść", now);
        UUID id = UUID.fromString(onlyOpenReminder().get("id").asText());

        monitor.processDue(now.plusMinutes(6));

        ReminderEntity reminder = reminderRepository.findById(id).orElseThrow();
        assertThat(reminder.getRemindersSent()).isEqualTo(1);
        assertThat(reminder.getNextReminderAt()).isCloseTo(now.plusMinutes(11), within(1, ChronoUnit.MILLIS));

        List<OutboxEventEntity> pushes = reminderPushes(id);
        assertThat(pushes).hasSize(1);
        JsonNode payload = objectMapper.readTree(pushes.get(0).getPayload());
        assertThat(payload.get("kind").asText()).isEqualTo("REMINDER");
        assertThat(payload.get("reminderId").asText()).isEqualTo(id.toString());
        assertThat(payload.get("priority").asText()).isEqualTo("CRITICAL");
        assertThat(payload.get("messageCount").asInt()).isEqualTo(1);
        assertThat(pushes.get(0).getPayload()).doesNotContain("tajna", BABCIA);

        // Ten sam moment drugi raz: termin już przesunięty, więc bez drugiego pusha.
        monitor.processDue(now.plusMinutes(6));
        assertThat(reminderPushes(id)).hasSize(1);
    }

    @Test
    void monitorDoesNothingBeforeTheInterval() throws Exception {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        event("SMS", SLABO_ZNANY, "POMOCY", now);
        UUID id = UUID.fromString(onlyOpenReminder().get("id").asText());

        monitor.processDue(now.plusMinutes(20)); // HIGH: co 30 minut

        assertThat(reminderPushes(id)).isEmpty();
    }

    @Test
    void highReminderExpiresAfter12Hours() throws Exception {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        event("SMS", SLABO_ZNANY, "POMOCY", now);
        UUID id = UUID.fromString(onlyOpenReminder().get("id").asText());

        monitor.processDue(now.plusHours(13));

        ReminderEntity reminder = reminderRepository.findById(id).orElseThrow();
        assertThat(reminder.getStatus()).isEqualTo(ReminderStatus.EXPIRED);
        assertThat(reminderPushes(id)).isEmpty();
        assertNoOpenReminders();
    }

    @Test
    void criticalReminderHasNoTimeLimit() throws Exception {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        event("SMS", BABCIA, "ok", now);
        UUID id = UUID.fromString(onlyOpenReminder().get("id").asText());

        monitor.processDue(now.plus(Duration.ofDays(2)));

        assertThat(reminderRepository.findById(id).orElseThrow().getStatus()).isEqualTo(ReminderStatus.OPEN);
        assertThat(reminderPushes(id)).hasSize(1);
    }

    @Test
    void monitorSkipsClosedReminders() throws Exception {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        event("SMS", BABCIA, "ok", now);
        String id = onlyOpenReminder().get("id").asText();
        answer(id, "YES").andExpect(status().isOk());

        monitor.processDue(now.plusMinutes(10));

        assertThat(reminderPushes(UUID.fromString(id))).isEmpty();
    }

    @Test
    void scheduledRunWorksThroughTheSamePathAsTheScheduler() {
        // Regresja: run() wywołuje processDue() w tej samej klasie, więc musi mieć własną transakcję.
        org.assertj.core.api.Assertions.assertThatCode(() -> monitor.run()).doesNotThrowAnyException();
    }

    // ---------- pomocnicze ----------

    private String register() throws Exception {
        String body = perform(post("/api/v1/auth/register"), null,
                "{\"email\":\"%s@test.pl\",\"password\":\"Haslo12345!\",\"verificationToken\":\"%s\"}"
                        .formatted(UUID.randomUUID(), TestPhones.verifiedToken(mockMvc)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + objectMapper.readTree(body).get("accessToken").asText();
    }

    private void contact(String name, String phone, String role) throws Exception {
        perform(post("/api/v1/contacts"), token,
                "{\"name\":\"%s\",\"phoneNumber\":\"%s\",\"priorityRole\":\"%s\"}".formatted(name, phone, role))
                .andExpect(status().isCreated());
    }

    private void event(String type, String sender, String content, OffsetDateTime occurredAt) throws Exception {
        String contentJson = content == null ? "null" : "\"" + content + "\"";
        perform(post("/api/v1/ingestion/events"), token,
                "{\"eventId\":\"%s\",\"type\":\"%s\",\"sender\":\"%s\",\"content\":%s,\"occurredAt\":\"%s\"}"
                        .formatted(UUID.randomUUID(), type, sender, contentJson, occurredAt))
                .andExpect(status().is2xxSuccessful());
    }

    private ResultActions answer(String id, String answer) throws Exception {
        return perform(post("/api/v1/reminders/" + id + "/answer"), token, "{\"answer\":\"" + answer + "\"}");
    }

    private JsonNode onlyOpenReminder() throws Exception {
        String body = mockMvc.perform(get("/api/v1/reminders").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get(0);
    }

    private void assertNoOpenReminders() throws Exception {
        mockMvc.perform(get("/api/v1/reminders").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    private List<OutboxEventEntity> reminderPushes(UUID reminderId) {
        return outboxRepository.findAll().stream()
                .filter(e -> ReminderMonitor.AGGREGATE_TYPE.equals(e.getAggregateType()))
                .filter(e -> reminderId.toString().equals(e.getAggregateId()))
                .toList();
    }

    private ResultActions perform(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
                                  String auth, String body) throws Exception {
        if (auth != null) {
            request.header("Authorization", auth);
        }
        return mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body));
    }
}