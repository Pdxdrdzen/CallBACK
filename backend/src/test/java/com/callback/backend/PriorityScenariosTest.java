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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Scenariusze S1–S8 z READAI §3 sprawdzane 1:1 przez HTTP (token → potok → wynik).
 * Słowo „POMOCY” ma poziom najwyższy (55 pkt), jak w tabeli z READAI §7.2.
 * Przypomnienia z oczekiwanych wyników (S1, S2, S5, S6) to osobne zadanie – tu sprawdzany jest poziom.
 */
@SpringBootTest
@AutoConfigureMockMvc
class PriorityScenariosTest {

    private static final String BABCIA = "+48600100300";
    private static final String RODZICE = "+48600100301";
    private static final String SLABO_ZNANY = "+48600100302";
    private static final String ZNAJOMY_NONE = "+48600100303";
    private static final String NIEZNANY = "+48600999999";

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

    private String token;

    @BeforeEach
    void setUp() {
        UserEntity user = userRepository.save(UserEntity.builder()
                .email(UUID.randomUUID() + "@test.pl").passwordHash("x").role("STANDARD").build());
        token = "Bearer " + jwtService.generateToken(user);

        contact(user, "Babcia", BABCIA, PriorityRole.CRITICAL);
        contact(user, "Rodzice", RODZICE, PriorityRole.MEDIUM);
        contact(user, "Słabo znany", SLABO_ZNANY, PriorityRole.LOW);
        contact(user, "Znajomy", ZNAJOMY_NONE, PriorityRole.NONE);
        keywordRepository.save(KeywordEntity.builder()
                .user(user).keyword("pomocy").weight(KeywordLevel.HIGHEST.points()).build());
    }

    private void contact(UserEntity user, String name, String phone, PriorityRole role) {
        contactRepository.save(ContactEntity.builder().user(user).name(name).phoneNumber(phone).priorityRole(role).build());
    }

    private ResultActions event(String type, String sender, String content) throws Exception {
        String contentField = content == null ? "" : ",\"content\":\"" + content + "\"";
        String json = """
                {"eventId":"%s","type":"%s","sender":"%s","occurredAt":"2026-12-12T10:00:00+01:00"%s}
                """.formatted(UUID.randomUUID(), type, sender, contentField);
        return mockMvc.perform(post("/api/v1/ingestion/events")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk());
    }

    private void keywordsFromUnknownNumbers(boolean enabled) throws Exception {
        mockMvc.perform(put("/api/v1/users/me/settings")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keywordsFromUnknownNumbers\":" + enabled + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keywordsFromUnknownNumbers").value(enabled));
    }

    @Test
    @DisplayName("S1: babcia (CRITICAL) pisze „ok” → CRITICAL")
    void s1() throws Exception {
        event("SMS", BABCIA, "ok").andExpect(jsonPath("$.priority").value("CRITICAL")).andExpect(jsonPath("$.score").value(80));
    }

    @Test
    @DisplayName("S2: babcia dzwoni, użytkownik nie odbiera → CRITICAL")
    void s2() throws Exception {
        event("MISSED_CALL", BABCIA, null).andExpect(jsonPath("$.priority").value("CRITICAL"));
    }

    @Test
    @DisplayName("S3: babcia dzwoni, użytkownik odbiera → bez priorytetu")
    void s3() throws Exception {
        event("ANSWERED_CALL", BABCIA, null).andExpect(jsonPath("$.priority").doesNotExist());
    }

    @Test
    @DisplayName("S4: rodzice (MEDIUM) piszą „kupisz chleb?” → MEDIUM, zwykłe powiadomienie")
    void s4() throws Exception {
        event("SMS", RODZICE, "kupisz chleb?").andExpect(jsonPath("$.priority").value("MEDIUM")).andExpect(jsonPath("$.score").value(25));
    }

    @Test
    @DisplayName("S5: rodzice piszą „POMOCY” → 25 + 55 = 80 → CRITICAL")
    void s5() throws Exception {
        event("SMS", RODZICE, "POMOCY").andExpect(jsonPath("$.priority").value("CRITICAL")).andExpect(jsonPath("$.score").value(80));
    }

    @Test
    @DisplayName("S6: słabo znana osoba (LOW) pisze „POMOCY” → 10 + 55 = 65 → HIGH")
    void s6() throws Exception {
        event("SMS", SLABO_ZNANY, "POMOCY").andExpect(jsonPath("$.priority").value("HIGH")).andExpect(jsonPath("$.score").value(65));
    }

    @Test
    @DisplayName("S7: nieznany numer pisze „POMOCY”, opcja wyłączona (domyślnie) → LOW")
    void s7() throws Exception {
        event("SMS", NIEZNANY, "POMOCY").andExpect(jsonPath("$.priority").value("LOW")).andExpect(jsonPath("$.score").value(0));
    }

    @Test
    @DisplayName("S8: nieznany numer pisze „POMOCY”, opcja włączona → 0 + 55 = 55 → HIGH")
    void s8() throws Exception {
        keywordsFromUnknownNumbers(true);

        event("SMS", NIEZNANY, "POMOCY").andExpect(jsonPath("$.priority").value("HIGH")).andExpect(jsonPath("$.score").value(55));
    }

    @Test
    @DisplayName("Kontakt NONE pisze „POMOCY” przy wyłączonej opcji → słowa działają, 55 → HIGH")
    void noneContactKeywordsAlwaysWork() throws Exception {
        event("SMS", ZNAJOMY_NONE, "POMOCY").andExpect(jsonPath("$.priority").value("HIGH")).andExpect(jsonPath("$.score").value(55));
    }

    @Test
    @DisplayName("Numer zastrzeżony pisze „POMOCY” → jak nieznany numer, LOW")
    void withheldNumberIsTreatedAsUnknown() throws Exception {
        event("SMS", "", "POMOCY").andExpect(jsonPath("$.priority").value("LOW"));
    }

    @Test
    @DisplayName("Ustawienie jest domyślnie wyłączone i można je z powrotem wyłączyć")
    void settingDefaultsToOffAndCanBeToggled() throws Exception {
        mockMvc.perform(get("/api/v1/users/me").header("Authorization", token))
                .andExpect(jsonPath("$.keywordsFromUnknownNumbers").value(false));

        keywordsFromUnknownNumbers(true);
        keywordsFromUnknownNumbers(false);

        event("SMS", NIEZNANY, "POMOCY").andExpect(jsonPath("$.priority").value("LOW"));
    }

    @Test
    @DisplayName("Ustawienie bez wartości → 400 z polem")
    void settingWithoutValueIsRejected() throws Exception {
        mockMvc.perform(put("/api/v1/users/me/settings")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.keywordsFromUnknownNumbers").exists());
    }
}