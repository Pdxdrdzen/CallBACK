package com.callback.backend;

import com.callback.backend.domain.model.KeywordLevel;
import com.callback.backend.domain.model.PriorityRole;
import com.callback.backend.infrastructure.messaging.OutboxEventPublisher;
import com.callback.backend.infrastructure.persistence.entity.ContactEntity;
import com.callback.backend.infrastructure.persistence.entity.KeywordEntity;
import com.callback.backend.infrastructure.persistence.entity.UserEntity;
import com.callback.backend.infrastructure.persistence.repository.ContactJpaRepository;
import com.callback.backend.infrastructure.persistence.repository.KeywordJpaRepository;
import com.callback.backend.infrastructure.persistence.repository.UserJpaRepository;
import com.callback.backend.infrastructure.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P1-1: przypadki skrajne klasyfikacji (READAI §7.3 i §9) sprawdzane przez HTTP, tak jak scenariusze
 * S1–S8 w {@link PriorityScenariosTest}: zapis numeru, polskie znaki, całe słowa, interpunkcja,
 * połączenia bez treści, oddzielenie danych użytkowników.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ClassificationEdgeCasesTest {

    private static final String BABCIA = "+48600100400";
    private static final String RODZICE = "+48600100401";
    private static final String SLABO_ZNANY = "+48600100402";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserJpaRepository userRepository;
    @Autowired
    private ContactJpaRepository contactRepository;
    @Autowired
    private KeywordJpaRepository keywordRepository;
    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private OutboxEventPublisher outboxEventPublisher;

    private UserEntity user;
    private String token;

    @BeforeEach
    void setUp() {
        user = newUser();
        token = "Bearer " + jwtService.generateToken(user);
        contact(user, "Babcia", BABCIA, PriorityRole.CRITICAL);
        contact(user, "Rodzice", RODZICE, PriorityRole.MEDIUM);
        contact(user, "Słabo znany", SLABO_ZNANY, PriorityRole.LOW);
        keyword(user, "pomocy", KeywordLevel.HIGHEST);
        keyword(user, "pomóż", KeywordLevel.HIGHEST);
        keyword(user, "pilne", KeywordLevel.HIGH);
    }

    private UserEntity newUser() {
        return userRepository.save(UserEntity.builder()
                .email(UUID.randomUUID() + "@test.pl").passwordHash("x").role("STANDARD").build());
    }

    private void contact(UserEntity owner, String name, String phone, PriorityRole role) {
        contactRepository.save(ContactEntity.builder().user(owner).name(name).phoneNumber(phone).priorityRole(role).build());
    }

    private void keyword(UserEntity owner, String word, KeywordLevel level) {
        keywordRepository.save(KeywordEntity.builder().user(owner).keyword(word).weight(level.points()).build());
    }

    private ResultActions event(String bearer, String type, String sender, String content) throws Exception {
        String contentField = content == null ? "" : ",\"content\":\"" + content + "\"";
        String json = """
                {"eventId":"%s","type":"%s","sender":"%s","occurredAt":"2026-12-13T10:00:00+01:00"%s}
                """.formatted(UUID.randomUUID(), type, sender, contentField);
        return mockMvc.perform(post("/api/v1/ingestion/events")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk());
    }

    @ParameterizedTest(name = "„{0}”")
    @DisplayName("§9: ten sam numer w różnym zapisie trafia w kontakt Krytyczny")
    @ValueSource(strings = {"600100400", "600 100 400", "600-100-400", "+48 600 100 400", "0048600100400", "+48600100400"})
    void numberFormats(String sender) throws Exception {
        event(token, "SMS", sender, "ok")
                .andExpect(jsonPath("$.priority").value("CRITICAL"))
                .andExpect(jsonPath("$.score").value(80));
    }

    @Test
    @DisplayName("§7.2: połączenia nie mają treści – „POMOCY” przy nieodebranym od rodziców nic nie dodaje")
    void callsIgnoreContent() throws Exception {
        event(token, "MISSED_CALL", RODZICE, "POMOCY")
                .andExpect(jsonPath("$.priority").value("MEDIUM"))
                .andExpect(jsonPath("$.score").value(25));
    }

    @Test
    @DisplayName("§7.3: polskie znaki ignorowane – „pomoz” pasuje do słowa „pomóż”")
    void withoutPolishCharacters() throws Exception {
        event(token, "SMS", SLABO_ZNANY, "pomoz mi prosze")
                .andExpect(jsonPath("$.priority").value("HIGH"))
                .andExpect(jsonPath("$.score").value(65));
    }

    @Test
    @DisplayName("§7.3: wielkie litery, wykrzykniki i emoji wokół słowa nie przeszkadzają")
    void punctuationAndEmoji() throws Exception {
        event(token, "SMS", RODZICE, "POMOCY!!! \uD83D\uDE4F")
                .andExpect(jsonPath("$.priority").value("CRITICAL"))
                .andExpect(jsonPath("$.score").value(80));
    }

    @Test
    @DisplayName("§7.3: dopasowanie do całych słów – „niepilne” nie uruchamia słowa „pilne”")
    void wholeWordsOnly() throws Exception {
        event(token, "SMS", RODZICE, "to niepilne, odezwij się kiedyś")
                .andExpect(jsonPath("$.priority").value("MEDIUM"))
                .andExpect(jsonPath("$.score").value(25));
    }

    @Test
    @DisplayName("§7.2: kilka słów w jednej wiadomości liczy się jak najsilniejsze, nie suma")
    void strongestKeywordOnly() throws Exception {
        event(token, "SMS", SLABO_ZNANY, "pilne pilne pomocy")
                .andExpect(jsonPath("$.priority").value("HIGH"))
                .andExpect(jsonPath("$.score").value(65));
    }

    @Test
    @DisplayName("Babcia ze słowem alarmowym – punkty sumują się ponad próg, poziom zostaje CRITICAL")
    void criticalContactWithKeyword() throws Exception {
        event(token, "SMS", BABCIA, "pomocy")
                .andExpect(jsonPath("$.priority").value("CRITICAL"))
                .andExpect(jsonPath("$.score").value(135));
    }

    @Test
    @DisplayName("Połączenie wychodzące nie dostaje priorytetu (służy tylko do zamykania przypomnień)")
    void outgoingCallHasNoPriority() throws Exception {
        event(token, "OUTGOING_CALL", BABCIA, null).andExpect(jsonPath("$.priority").doesNotExist());
    }

    @Test
    @DisplayName("Kontakty i słowa jednego użytkownika nie wpływają na drugiego")
    void usersAreIsolated() throws Exception {
        UserEntity other = newUser();
        String otherToken = "Bearer " + jwtService.generateToken(other);

        // Dla drugiego użytkownika numer babci to nieznany numer, a „pomocy” nie jest jego słowem.
        event(otherToken, "SMS", BABCIA, "pomocy")
                .andExpect(jsonPath("$.priority").value("LOW"))
                .andExpect(jsonPath("$.score").value(0));
    }
}
