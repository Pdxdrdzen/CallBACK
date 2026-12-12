package com.callback.backend.infrastructure.web.controller;

import com.callback.backend.domain.model.KeywordLevel;
import com.callback.backend.domain.model.PriorityRole;
import com.callback.backend.infrastructure.messaging.OutboxEventPublisher;
import com.callback.backend.infrastructure.persistence.entity.ContactEntity;
import com.callback.backend.infrastructure.persistence.entity.IncomingMessageEntity;
import com.callback.backend.infrastructure.persistence.entity.KeywordEntity;
import com.callback.backend.infrastructure.persistence.entity.UserEntity;
import com.callback.backend.infrastructure.persistence.repository.ContactJpaRepository;
import com.callback.backend.infrastructure.persistence.repository.IncomingMessageJpaRepository;
import com.callback.backend.infrastructure.persistence.repository.KeywordJpaRepository;
import com.callback.backend.infrastructure.persistence.repository.OutboxEventJpaRepository;
import com.callback.backend.infrastructure.persistence.repository.UserJpaRepository;
import com.callback.backend.infrastructure.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Przyjmowanie zdarzeń przez HTTP z prawdziwym JWT: odbiorca z tokena (P0-3) i model zdarzenia (P0-6).
 */
@SpringBootTest
@AutoConfigureMockMvc
class IngestionControllerTest {

    private static final String URL = "/api/v1/ingestion/events";
    private static final String AT = "2026-12-09T10:15:00+01:00";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserJpaRepository userRepository;
    @Autowired
    private ContactJpaRepository contactRepository;
    @Autowired
    private IncomingMessageJpaRepository messageRepository;
    @Autowired
    private OutboxEventJpaRepository outboxRepository;
    @Autowired
    private KeywordJpaRepository keywordRepository;
    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private OutboxEventPublisher outboxEventPublisher;

    private UserEntity alice;
    private UserEntity bob;

    @BeforeEach
    void setUp() {
        alice = saveUser();
        bob = saveUser();
        contactRepository.save(ContactEntity.builder()
                .user(alice).name("Babcia").phoneNumber("+48600100300").priorityRole(PriorityRole.CRITICAL).build());
    }

    private UserEntity saveUser() {
        return userRepository.save(UserEntity.builder()
                .email(UUID.randomUUID() + "@test.pl")
                .passwordHash("x")
                .role("STANDARD")
                .build());
    }

    private ResultActions send(UserEntity user, String json) throws Exception {
        var request = post(URL).contentType(MediaType.APPLICATION_JSON).content(json);
        if (user != null) {
            request.header("Authorization", "Bearer " + jwtService.generateToken(user));
        }
        return mockMvc.perform(request);
    }

    private static String event(UUID eventId, String type, String sender, String content) {
        String contentField = content == null ? "" : ",\"content\":\"" + content + "\"";
        return """
                {"eventId":"%s","type":"%s","sender":"%s","occurredAt":"%s"%s}
                """.formatted(eventId, type, sender, AT, contentField);
    }

    private List<IncomingMessageEntity> messagesOf(UserEntity user) {
        return messageRepository.findAllByRecipientUserIdOrderByCreatedAtDesc(user.getId());
    }

    private long outboxEntriesFor(UUID eventId) {
        // Payload niesie id zapisanego zdarzenia (messageId), a nie eventId z telefonu (P1-4).
        return messageRepository.findAll().stream()
                .filter(m -> m.getEventId().equals(eventId))
                .mapToLong(m -> outboxRepository.findAll().stream()
                        .filter(e -> e.getAggregateId().equals(m.getId().toString()))
                        .count())
                .sum();
    }

    @Test
    void messageGoesToTokenOwnerEvenIfJsonNamesSomeoneElse() throws Exception {
        String json = """
                {"recipientUserId":"%s","eventId":"%s","type":"SMS","sender":"600100300","content":"Zadzwoń","occurredAt":"%s"}
                """.formatted(bob.getId(), UUID.randomUUID(), AT);

        send(alice, json).andExpect(status().isOk());

        assertEquals(1, messagesOf(alice).size());
        assertTrue(messagesOf(bob).isEmpty());
    }

    @Test
    void withoutTokenNothingIsSaved() throws Exception {
        send(null, event(UUID.randomUUID(), "SMS", "600100300", "Zadzwoń")).andExpect(status().is4xxClientError());

        assertTrue(messagesOf(alice).isEmpty());
    }

    @Test
    void smsFromCriticalContactIsCriticalAndStoredWithEventData() throws Exception {
        UUID eventId = UUID.randomUUID();

        send(alice, event(eventId, "SMS", "600 100 300", "Zadzwoń"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PROCESSED"))
                .andExpect(jsonPath("$.eventId").value(eventId.toString()))
                .andExpect(jsonPath("$.type").value("SMS"))
                .andExpect(jsonPath("$.priority").value("CRITICAL"))
                .andExpect(jsonPath("$.score").value(80));

        IncomingMessageEntity saved = messagesOf(alice).get(0);
        assertEquals(eventId, saved.getEventId());
        assertEquals("Zadzwoń", saved.getRawContent());
        assertEquals(java.time.OffsetDateTime.parse(AT).toInstant(), saved.getOccurredAt().toInstant());
        assertEquals(1, outboxEntriesFor(eventId));
    }

    @Test
    void sameEventSentTwiceIsStoredAndPublishedOnce() throws Exception {
        UUID eventId = UUID.randomUUID();
        String json = event(eventId, "SMS", "600100300", "Zadzwoń");

        send(alice, json).andExpect(jsonPath("$.status").value("PROCESSED"));
        send(alice, json)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DUPLICATE"))
                .andExpect(jsonPath("$.priority").value("CRITICAL"))
                .andExpect(jsonPath("$.score").value(80));

        assertEquals(1, messagesOf(alice).size());
        assertEquals(1, outboxEntriesFor(eventId));
    }

    @Test
    void sameEventIdFromAnotherUserIsNotADuplicate() throws Exception {
        UUID eventId = UUID.randomUUID();

        send(alice, event(eventId, "SMS", "600100300", "Zadzwoń")).andExpect(jsonPath("$.status").value("PROCESSED"));
        send(bob, event(eventId, "SMS", "600100300", "Zadzwoń")).andExpect(jsonPath("$.status").value("PROCESSED"));

        assertEquals(1, messagesOf(alice).size());
        assertEquals(1, messagesOf(bob).size());
    }

    @Test
    void missedCallFromCriticalContactIsCriticalWithoutContent() throws Exception {
        UUID eventId = UUID.randomUUID();

        send(alice, event(eventId, "MISSED_CALL", "+48600100300", "zignorowana treść"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.priority").value("CRITICAL"));

        assertNull(messagesOf(alice).get(0).getRawContent());
        assertEquals(1, outboxEntriesFor(eventId));
    }

    @Test
    void answeredCallIsStoredWithoutPriorityAndWithoutPush() throws Exception {
        UUID eventId = UUID.randomUUID();

        send(alice, event(eventId, "ANSWERED_CALL", "600100300", null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PROCESSED"))
                .andExpect(jsonPath("$.priority").doesNotExist());

        IncomingMessageEntity saved = messagesOf(alice).get(0);
        assertNull(saved.getCalculatedPriority());
        assertNull(saved.getPriorityScore());
        assertEquals(0, outboxEntriesFor(eventId));
    }

    @Test
    void keywordMatchesWithoutPolishCharactersAndPunctuationButNotInsideWord() throws Exception {
        contactRepository.save(ContactEntity.builder()
                .user(alice).name("Kolega").phoneNumber("+48600100400").priorityRole(PriorityRole.LOW).build());
        keywordRepository.save(KeywordEntity.builder().user(alice).keyword("pomóż").weight(KeywordLevel.HIGHEST.points()).build());
        keywordRepository.save(KeywordEntity.builder().user(alice).keyword("pilne").weight(KeywordLevel.HIGHEST.points()).build());

        send(alice, event(UUID.randomUUID(), "SMS", "600100400", "POMOZ!!! 🚑"))
                .andExpect(jsonPath("$.priority").value("HIGH"))
                .andExpect(jsonPath("$.score").value(65));

        send(alice, event(UUID.randomUUID(), "SMS", "600100400", "to niepilne"))
                .andExpect(jsonPath("$.priority").value("LOW"))
                .andExpect(jsonPath("$.score").value(10));
    }

    @Test
    void missingEventIdIsRejected() throws Exception {
        send(alice, """
                {"type":"SMS","sender":"600100300","content":"Zadzwoń","occurredAt":"%s"}
                """.formatted(AT))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.eventId").exists());

        assertTrue(messagesOf(alice).isEmpty());
    }

    @Test
    void unknownTypeIsRejected() throws Exception {
        send(alice, event(UUID.randomUUID(), "FAX", "600100300", "x")).andExpect(status().isBadRequest());

        assertTrue(messagesOf(alice).isEmpty());
    }
}