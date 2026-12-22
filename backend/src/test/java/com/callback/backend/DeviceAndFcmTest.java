package com.callback.backend;

import com.callback.backend.application.push.PushPayload;
import com.callback.backend.domain.model.EventType;
import com.callback.backend.domain.model.PriorityLevel;
import com.callback.backend.infrastructure.messaging.OutboxEventPublisher;
import com.callback.backend.infrastructure.notification.FcmGateway;
import com.callback.backend.infrastructure.notification.FcmNotificationService;
import com.callback.backend.infrastructure.persistence.entity.UserDeviceEntity;
import com.callback.backend.infrastructure.persistence.repository.UserDeviceJpaRepository;
import com.callback.backend.infrastructure.persistence.repository.UserJpaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P1-5: rejestracja tokenów FCM i wysyłka na urządzenia odbiorcy. Prawdziwy FCM jest zastąpiony
 * przez {@link FcmGateway}, żeby sprawdzić obsługę nieaktualnych tokenów i chwilowych błędów.
 */
@SpringBootTest
@AutoConfigureMockMvc
class DeviceAndFcmTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserDeviceJpaRepository deviceRepository;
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

    // ---------- rejestracja tokenów ----------

    @Test
    void registeringTheSameTokenTwiceKeepsOneDevice() throws Exception {
        String fcm = "fcm-" + UUID.randomUUID();
        registerDevice(token, fcm).andExpect(status().isNoContent());
        registerDevice(token, fcm).andExpect(status().isNoContent());

        assertThat(deviceRepository.findAllByUserId(userId(email))).extracting(UserDeviceEntity::getFcmToken)
                .containsExactly(fcm);
    }

    @Test
    void tokenRegisteredByAnotherAccountMovesToThatAccount() throws Exception {
        String fcm = "fcm-" + UUID.randomUUID();
        registerDevice(token, fcm).andExpect(status().isNoContent());
        String otherEmail = UUID.randomUUID() + "@test.pl";
        String other = register(otherEmail);

        // Ten sam telefon, inne konto: pierwszy użytkownik nie może dalej dostawać pushy na ten telefon.
        registerDevice(other, fcm).andExpect(status().isNoContent());

        assertThat(deviceRepository.findAllByUserId(userId(email))).isEmpty();
        assertThat(deviceRepository.findAllByUserId(userId(otherEmail))).hasSize(1);
    }

    @Test
    void unregisterRemovesOnlyOwnToken() throws Exception {
        String fcm = "fcm-" + UUID.randomUUID();
        registerDevice(token, fcm).andExpect(status().isNoContent());
        String stranger = register(UUID.randomUUID() + "@test.pl");

        unregisterDevice(stranger, fcm).andExpect(status().isNoContent());
        assertThat(deviceRepository.findByFcmToken(fcm)).isPresent();

        unregisterDevice(token, fcm).andExpect(status().isNoContent());
        assertThat(deviceRepository.findByFcmToken(fcm)).isEmpty();
    }

    @Test
    void blankTokenGives400() throws Exception {
        registerDevice(token, "  ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.token").exists());
    }

    // ---------- wysyłka ----------

    @Test
    void pushGoesToEveryDeviceWithChannelAndUrgency() throws Exception {
        registerDevice(token, "phone-1").andExpect(status().isNoContent());
        registerDevice(token, "phone-2").andExpect(status().isNoContent());
        when(gateway.send(any(), anyMap(), anyBoolean())).thenReturn(FcmGateway.Result.SENT);

        fcmNotificationService.send(event(PriorityLevel.CRITICAL));

        verify(gateway).send(eq("phone-1"), eq(expectedData("callback_critical")), eq(true));
        verify(gateway).send(eq("phone-2"), anyMap(), eq(true));
    }

    @Test
    void mediumPushIsNotUrgent() throws Exception {
        registerDevice(token, "phone-m").andExpect(status().isNoContent());
        when(gateway.send(any(), anyMap(), anyBoolean())).thenReturn(FcmGateway.Result.SENT);

        fcmNotificationService.send(event(PriorityLevel.MEDIUM));

        verify(gateway).send(eq("phone-m"), anyMap(), eq(false));
    }

    @Test
    void invalidTokenIsRemovedAndOtherDevicesStillGetPush() throws Exception {
        registerDevice(token, "dead-" + email).andExpect(status().isNoContent());
        registerDevice(token, "alive-" + email).andExpect(status().isNoContent());
        when(gateway.send(eq("dead-" + email), anyMap(), anyBoolean())).thenReturn(FcmGateway.Result.INVALID_TOKEN);
        when(gateway.send(eq("alive-" + email), anyMap(), anyBoolean())).thenReturn(FcmGateway.Result.SENT);

        fcmNotificationService.send(event(PriorityLevel.HIGH));

        assertThat(deviceRepository.findAllByUserId(userId(email))).extracting(UserDeviceEntity::getFcmToken)
                .containsExactly("alive-" + email);
    }

    @Test
    void temporaryFailureIsRethrownAfterTryingAllDevices() throws Exception {
        registerDevice(token, "flaky-" + email).andExpect(status().isNoContent());
        registerDevice(token, "ok-" + email).andExpect(status().isNoContent());
        when(gateway.send(eq("flaky-" + email), anyMap(), anyBoolean()))
                .thenThrow(new FcmGateway.FcmTemporaryException("FCM: UNAVAILABLE", null));
        when(gateway.send(eq("ok-" + email), anyMap(), anyBoolean())).thenReturn(FcmGateway.Result.SENT);

        // Wyjątek = kolejka ponowi wiadomość (P1-3); token nie jest usuwany, bo błąd jest chwilowy.
        assertThatThrownBy(() -> fcmNotificationService.send(event(PriorityLevel.CRITICAL)))
                .isInstanceOf(FcmGateway.FcmTemporaryException.class);
        verify(gateway).send(eq("ok-" + email), anyMap(), anyBoolean());
        assertThat(deviceRepository.findAllByUserId(userId(email))).hasSize(2);
    }

    @Test
    void withoutDevicesPushIsSkipped() {
        fcmNotificationService.send(event(PriorityLevel.CRITICAL));

        verify(gateway, never()).send(any(), anyMap(), anyBoolean());
    }

    // ---------- pomocnicze ----------

    private UUID messageId = UUID.randomUUID();

    private PushPayload event(PriorityLevel level) {
        return PushPayload.event(userId(email), level, messageId, EventType.SMS);
    }

    private Map<String, String> expectedData(String channel) {
        // Reguła domyślna dla CRITICAL (P1-6): alarm, długa wibracja, omijanie „Nie przeszkadzać”.
        return Map.of("kind", "EVENT", "priority", "CRITICAL", "channelId", channel,
                "messageId", messageId.toString(), "eventType", "SMS",
                "sound", "ALARM", "vibration", "LONG", "overrideDnd", "true");
    }

    private UUID userId(String address) {
        return userRepository.findByEmail(address).orElseThrow().getId();
    }

    private String register(String address) throws Exception {
        String body = mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"Haslo12345!\",\"verificationToken\":\"%s\"}".formatted(address, TestPhones.verifiedToken(mockMvc))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + objectMapper.readTree(body).get("accessToken").asText();
    }

    private ResultActions registerDevice(String auth, String fcmToken) throws Exception {
        return mockMvc.perform(post("/api/v1/users/me/devices").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"%s\"}".formatted(fcmToken)));
    }

    private ResultActions unregisterDevice(String auth, String fcmToken) throws Exception {
        return mockMvc.perform(delete("/api/v1/users/me/devices").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"%s\"}".formatted(fcmToken)));
    }
}