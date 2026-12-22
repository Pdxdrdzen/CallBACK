package com.callback.backend;

import com.callback.backend.infrastructure.messaging.OutboxEventPublisher;
import com.callback.backend.infrastructure.persistence.entity.RefreshTokenEntity;
import com.callback.backend.infrastructure.persistence.repository.RefreshTokenJpaRepository;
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
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** P1-8: krótki access token, refresh token z rotacją, wykrywanie ponownego użycia i wylogowanie. */
@SpringBootTest
@AutoConfigureMockMvc
class RefreshTokenTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private RefreshTokenJpaRepository refreshTokens;

    @MockitoBean private OutboxEventPublisher outboxEventPublisher;

    private String email;

    @BeforeEach
    void setUp() throws Exception {
        email = UUID.randomUUID() + "@test.pl";
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"Haslo12345!\",\"verificationToken\":\"%s\"}".formatted(email, TestPhones.verifiedToken(mockMvc))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty());
    }

    @Test
    void loginReturnsShortAccessTokenAndRefreshToken() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(credentials()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(jsonPath("$.refreshExpiresIn").value(30 * 24 * 3600));
    }

    @Test
    void refreshGivesWorkingPairAndOldRefreshTokenStopsWorking() throws Exception {
        JsonNode first = login();
        JsonNode second = body(refresh(first.get("refreshToken").asText()).andExpect(status().isOk()));

        assertThat(second.get("refreshToken").asText()).isNotEqualTo(first.get("refreshToken").asText());
        mockMvc.perform(get("/api/v1/reminders").header("Authorization", "Bearer " + second.get("accessToken").asText()))
                .andExpect(status().isOk());

        refresh(first.get("refreshToken").asText())
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Sesja wygasła. Zaloguj się ponownie."));
    }

    @Test
    void reusingConsumedTokenRevokesWholeFamily() throws Exception {
        String r1 = login().get("refreshToken").asText();
        String r2 = body(refresh(r1).andExpect(status().isOk())).get("refreshToken").asText();

        // Ktoś użył skopiowanego r1 – r2 też przestaje działać, obaj muszą zalogować się ponownie.
        refresh(r1).andExpect(status().isUnauthorized());
        refresh(r2).andExpect(status().isUnauthorized());
    }

    @Test
    void otherDevicesSurviveReuseAndLogout() throws Exception {
        String phone = login().get("refreshToken").asText();
        String tablet = login().get("refreshToken").asText();

        mockMvc.perform(post("/api/v1/auth/logout").contentType(MediaType.APPLICATION_JSON).content(json(phone)))
                .andExpect(status().isNoContent());

        refresh(phone).andExpect(status().isUnauthorized());
        refresh(tablet).andExpect(status().isOk());
    }

    @Test
    void logoutRevokesRotatedSuccessorsAndIsIdempotent() throws Exception {
        String r1 = login().get("refreshToken").asText();
        String r2 = body(refresh(r1).andExpect(status().isOk())).get("refreshToken").asText();

        mockMvc.perform(post("/api/v1/auth/logout").contentType(MediaType.APPLICATION_JSON).content(json(r1)))
                .andExpect(status().isNoContent());
        refresh(r2).andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/logout").contentType(MediaType.APPLICATION_JSON).content(json("nieznany")))
                .andExpect(status().isNoContent());
    }

    @Test
    void expiredRefreshTokenIsRejected() throws Exception {
        String token = login().get("refreshToken").asText();
        List<RefreshTokenEntity> mine = refreshTokens.findAllByUserEmail(email);
        mine.forEach(t -> t.setExpiresAt(OffsetDateTime.now().minusMinutes(1)));
        refreshTokens.saveAll(mine);

        refresh(token).andExpect(status().isUnauthorized());
    }

    @Test
    void databaseStoresOnlyHashOfToken() throws Exception {
        String token = login().get("refreshToken").asText();

        assertThat(refreshTokens.findAll())
                .extracting(RefreshTokenEntity::getTokenHash)
                .doesNotContain(token)
                .allSatisfy(hash -> assertThat(hash).hasSize(64));
    }

    @Test
    void unknownOrMissingTokenIsRejected() throws Exception {
        refresh("to-nie-jest-token").andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.refreshToken").exists());
    }

    @Test
    void refreshTokenIsNotAnAccessToken() throws Exception {
        String token = login().get("refreshToken").asText();
        mockMvc.perform(get("/api/v1/reminders").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").exists());
        mockMvc.perform(get("/api/v1/reminders")).andExpect(status().isUnauthorized());
    }

    private JsonNode login() throws Exception {
        return body(mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(credentials()))
                .andExpect(status().isOk()));
    }

    private ResultActions refresh(String token) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON).content(json(token)));
    }

    private JsonNode body(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private String credentials() {
        return "{\"email\":\"%s\",\"password\":\"Haslo12345!\"}".formatted(email);
    }

    private static String json(String token) {
        return "{\"refreshToken\":\"%s\"}".formatted(token);
    }
}
