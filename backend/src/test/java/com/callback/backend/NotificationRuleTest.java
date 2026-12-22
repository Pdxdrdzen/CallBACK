package com.callback.backend;

import com.callback.backend.application.push.PushPayload;
import com.callback.backend.domain.model.EventType;
import com.callback.backend.domain.model.PriorityLevel;
import com.callback.backend.infrastructure.messaging.OutboxEventPublisher;
import com.callback.backend.infrastructure.notification.FcmGateway;
import com.callback.backend.infrastructure.notification.FcmNotificationService;
import com.callback.backend.infrastructure.persistence.repository.UserJpaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** P1-6: reguły powiadomień per poziom – wartości domyślne z READAI §8.1, zmiana, reset i użycie w pushu. */
@SpringBootTest
@AutoConfigureMockMvc
class NotificationRuleTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserJpaRepository userRepository;
    @Autowired private FcmNotificationService fcmNotificationService;

    @MockitoBean private OutboxEventPublisher outboxEventPublisher;
    @MockitoBean private FcmGateway gateway;

    private String email;
    private String token;

    @BeforeEach
    void setUp() throws Exception {
        email = UUID.randomUUID() + "@test.pl";
        token = register(email);
    }

    @Test
    void defaultsFollowReadaiTable() throws Exception {
        mockMvc.perform(get("/api/v1/notification-rules").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].level").value("CRITICAL"))
                .andExpect(jsonPath("$[0].sound").value("ALARM"))
                .andExpect(jsonPath("$[0].vibration").value("LONG"))
                .andExpect(jsonPath("$[0].overrideDnd").value(true))
                .andExpect(jsonPath("$[1].level").value("HIGH"))
                .andExpect(jsonPath("$[1].sound").value("LOUD"))
                .andExpect(jsonPath("$[1].overrideDnd").value(false))
                .andExpect(jsonPath("$[2].sound").value("DEFAULT"))
                .andExpect(jsonPath("$[3].level").value("LOW"))
                .andExpect(jsonPath("$[3].sound").value("SILENT"))
                .andExpect(jsonPath("$[3].vibration").value("NONE"))
                .andExpect(jsonPath("$[0].custom").value(false));
    }

    @Test
    void userCanChangeAndResetALevel() throws Exception {
        rule("HIGH", "{\"sound\":\"ALARM\",\"vibration\":\"LONG\",\"overrideDnd\":true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.custom").value(true))
                .andExpect(jsonPath("$.overrideDnd").value(true));

        mockMvc.perform(get("/api/v1/notification-rules").header("Authorization", token))
                .andExpect(jsonPath("$[1].sound").value("ALARM"))
                .andExpect(jsonPath("$[1].custom").value(true))
                .andExpect(jsonPath("$[0].custom").value(false));

        mockMvc.perform(delete("/api/v1/notification-rules/HIGH").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sound").value("LOUD"))
                .andExpect(jsonPath("$.custom").value(false));
    }

    @Test
    void changingTwiceKeepsOneRule() throws Exception {
        rule("LOW", "{\"sound\":\"DEFAULT\",\"vibration\":\"SHORT\",\"overrideDnd\":false}").andExpect(status().isOk());
        rule("LOW", "{\"sound\":\"LOUD\",\"vibration\":\"NONE\",\"overrideDnd\":false}").andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/notification-rules").header("Authorization", token))
                .andExpect(jsonPath("$[3].sound").value("LOUD"))
                .andExpect(jsonPath("$[3].vibration").value("NONE"));
    }

    @Test
    void dndOverrideOnlyForCriticalAndHigh() throws Exception {
        rule("MEDIUM", "{\"sound\":\"LOUD\",\"vibration\":\"SHORT\",\"overrideDnd\":true}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.overrideDnd").exists());
    }

    @Test
    void invalidInputGives400() throws Exception {
        rule("PILNE", "{\"sound\":\"LOUD\",\"vibration\":\"SHORT\",\"overrideDnd\":false}")
                .andExpect(status().isBadRequest());
        rule("HIGH", "{\"sound\":\"GLOSNO\",\"vibration\":\"SHORT\",\"overrideDnd\":false}")
                .andExpect(status().isBadRequest());
        rule("HIGH", "{\"vibration\":\"SHORT\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.sound").exists())
                .andExpect(jsonPath("$.fields.overrideDnd").exists());
    }

    @Test
    void rulesAreSeparatePerUser() throws Exception {
        rule("CRITICAL", "{\"sound\":\"SILENT\",\"vibration\":\"NONE\",\"overrideDnd\":false}").andExpect(status().isOk());
        String other = register(UUID.randomUUID() + "@test.pl");

        mockMvc.perform(get("/api/v1/notification-rules").header("Authorization", other))
                .andExpect(jsonPath("$[0].sound").value("ALARM"))
                .andExpect(jsonPath("$[0].custom").value(false));
    }

    @Test
    void pushCarriesTheUsersRuleForTheLevel() throws Exception {
        rule("CRITICAL", "{\"sound\":\"LOUD\",\"vibration\":\"SHORT\",\"overrideDnd\":false}").andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/users/me/devices").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"rule-phone-" + email + "\"}"))
                .andExpect(status().isNoContent());
        when(gateway.send(anyString(), anyMap(), anyBoolean())).thenReturn(FcmGateway.Result.SENT);

        UUID userId = userRepository.findByEmail(email).orElseThrow().getId();
        fcmNotificationService.send(PushPayload.event(userId, PriorityLevel.CRITICAL, UUID.randomUUID(), EventType.SMS));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, String>> data = ArgumentCaptor.forClass(Map.class);
        verify(gateway).send(eq("rule-phone-" + email), data.capture(), eq(true));
        assertThat(data.getValue()).containsEntry("sound", "LOUD")
                .containsEntry("vibration", "SHORT")
                .containsEntry("overrideDnd", "false")
                .containsEntry("channelId", "callback_critical");
    }

    private ResultActions rule(String level, String body) throws Exception {
        return mockMvc.perform(put("/api/v1/notification-rules/" + level).header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private String register(String address) throws Exception {
        String body = mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"Haslo12345!\",\"verificationToken\":\"%s\"}".formatted(address, TestPhones.verifiedToken(mockMvc))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + objectMapper.readTree(body).get("accessToken").asText();
    }
}