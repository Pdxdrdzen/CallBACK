package com.callback.backend;

import com.callback.backend.infrastructure.messaging.OutboxEventPublisher;
import com.callback.backend.infrastructure.persistence.entity.PhoneVerificationEntity;
import com.callback.backend.infrastructure.persistence.repository.PhoneVerificationJpaRepository;
import com.callback.backend.infrastructure.sms.SmsGateway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** P1-17: kod SMS przed rejestracją i zasady hasła. */
@SpringBootTest
@AutoConfigureMockMvc
class PhoneVerificationTest {

    private static final String PHONE = "+48601234567";
    private static final String PASSWORD = "Haslo12345!";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PhoneVerificationJpaRepository repository;

    @MockitoBean private SmsGateway smsGateway;
    @MockitoBean private OutboxEventPublisher outboxEventPublisher;

    @BeforeEach
    void clean() {
        repository.deleteAll();
    }

    @Test
    void codeThenTokenThenAccountWithTheVerifiedNumber() throws Exception {
        sendCode("601 234 567").andExpect(status().isOk())
                .andExpect(jsonPath("$.phoneNumber").value(PHONE))
                .andExpect(jsonPath("$.resendAfter").value(60));
        String token = tokenFrom(verifyCode(sentCode()).andExpect(status().isOk()));

        String body = register(token, PASSWORD).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        mockMvc.perform(get("/api/v1/users/me")
                        .header("Authorization", "Bearer " + objectMapper.readTree(body).get("accessToken").asText()))
                .andExpect(jsonPath("$.phoneNumber").value(PHONE));
    }

    @ParameterizedTest
    @ValueSource(strings = {"123456789", "221234567", "600", "abc", "+48 000 000 000", ""})
    void notAMobileNumberIsRejectedWithoutSendingSms(String phone) throws Exception {
        sendCode(phone).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields.phoneNumber").exists());
        verifyNoInteractions(smsGateway);
    }

    @Test
    void accountCannotBeCreatedWithoutVerifiedNumber() throws Exception {
        json("/api/v1/auth/register", Map.of("email", email(), "password", PASSWORD, "phoneNumber", PHONE))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields.verificationToken").exists());
        register("zmyslony-token", PASSWORD)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields.verificationToken").exists());
    }

    @Test
    void codeStopsWorkingAfterFiveWrongAttempts() throws Exception {
        sendCode(PHONE);
        String code = sentCode();
        String wrong = code.equals("000000") ? "111111" : "000000";
        for (int i = 0; i < 5; i++) {
            verifyCode(wrong).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields.code").exists());
        }
        verifyCode(code).andExpect(status().isBadRequest());
    }

    @Test
    void codeWorksOnlyOnceAndNotAfterExpiry() throws Exception {
        sendCode(PHONE);
        String code = sentCode();
        verifyCode(code).andExpect(status().isOk());
        verifyCode(code).andExpect(status().isBadRequest());

        change(v -> v.setLastSentAt(v.getLastSentAt().minusMinutes(2)));
        sendCode(PHONE).andExpect(status().isOk());
        change(v -> v.setCodeExpiresAt(v.getCodeExpiresAt().minusMinutes(11)));
        verifyCode(sentCode()).andExpect(status().isBadRequest());
    }

    @Test
    void nextCodeOnlyAfterAMinuteAndNoMoreThanFiveADay() throws Exception {
        sendCode(PHONE).andExpect(status().isOk());
        sendCode(PHONE).andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));

        for (int i = 0; i < 4; i++) {
            change(v -> v.setLastSentAt(v.getLastSentAt().minusMinutes(2)));
            sendCode(PHONE).andExpect(status().isOk());
        }
        change(v -> v.setLastSentAt(v.getLastSentAt().minusMinutes(2)));
        sendCode(PHONE).andExpect(status().isTooManyRequests());

        change(v -> v.setWindowStart(v.getWindowStart().minusDays(1)));
        sendCode(PHONE).andExpect(status().isOk());
    }

    @Test
    void failedSmsDoesNotUseUpTheLimit() throws Exception {
        doThrow(new IllegalStateException("bramka nie działa")).when(smsGateway).send(anyString(), anyString());
        sendCode(PHONE).andExpect(status().isInternalServerError());
        reset(smsGateway);
        sendCode(PHONE).andExpect(status().isOk());
    }

    @Test
    void tokenWorksOnceAndSurvivesFailedRegistration() throws Exception {
        String taken = email();
        json("/api/v1/auth/register", Map.of("email", taken, "password", PASSWORD,
                "verificationToken", TestPhones.verifiedToken(mockMvc))).andExpect(status().isOk());

        sendCode(PHONE);
        String token = tokenFrom(verifyCode(sentCode()));
        json("/api/v1/auth/register", Map.of("email", taken, "password", PASSWORD, "verificationToken", token))
                .andExpect(status().isConflict());
        register(token, PASSWORD).andExpect(status().isOk());
        register(token, PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.verificationToken").exists());
    }

    @Test
    void onlyHashesAreStored() throws Exception {
        sendCode(PHONE);
        String code = sentCode();
        assertThat(entry().getCodeHash()).doesNotContain(code);
        String token = tokenFrom(verifyCode(code));
        assertThat(entry().getTokenHash()).isNotEqualTo(token);
    }

    @Test
    void firstNameIsSavedAndCanBeChangedOrRemoved() throws Exception {
        String body = json("/api/v1/auth/register", Map.of("firstName", "  Ola ", "email", email(), "password", PASSWORD,
                "verificationToken", TestPhones.verifiedToken(mockMvc)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String auth = "Bearer " + objectMapper.readTree(body).get("accessToken").asText();
        mockMvc.perform(get("/api/v1/users/me").header("Authorization", auth))
                .andExpect(jsonPath("$.firstName").value("Ola"));

        updateProfile(auth, "{\"firstName\":\"Ala\",\"phoneNumber\":\"600100200\"}")
                .andExpect(jsonPath("$.firstName").value("Ala"));
        updateProfile(auth, "{\"phoneNumber\":\"600100200\"}").andExpect(jsonPath("$.firstName").value("Ala"));
        updateProfile(auth, "{\"firstName\":\"\",\"phoneNumber\":\"600100200\"}")
                .andExpect(jsonPath("$.firstName").doesNotExist());
        updateProfile(auth, "{\"firstName\":\"%s\",\"phoneNumber\":\"600100200\"}".formatted("a".repeat(51)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields.firstName").exists());
    }

    private ResultActions updateProfile(String auth, String body) throws Exception {
        return mockMvc.perform(put("/api/v1/users/me").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Has12!", "haslo12345!", "HASLO12345!", "HasloHaslo!", "Haslo12345", "Haslo 12345", ""})
    void weakPasswordIsRejected(String password) throws Exception {
        register("dowolny", password).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.password").exists());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Haslo12!", "Żółw_żółw1", "Aa1 aaaa?"})
    void strongPasswordIsAccepted(String password) throws Exception {
        register(TestPhones.verifiedToken(mockMvc), password).andExpect(status().isOk());
    }

    @Test
    void passwordLongerThanBcryptLimitGivesReadableError() throws Exception {
        register(TestPhones.verifiedToken(mockMvc), "Aa1!" + "ż".repeat(40)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.password").value("Hasło jest za długie"));
    }

    private ResultActions sendCode(String phone) throws Exception {
        return json("/api/v1/auth/phone/code", Map.of("phoneNumber", phone));
    }

    private ResultActions verifyCode(String code) throws Exception {
        return json("/api/v1/auth/phone/verify", Map.of("phoneNumber", PHONE, "code", code));
    }

    private ResultActions register(String token, String password) throws Exception {
        return json("/api/v1/auth/register", Map.of("email", email(), "password", password, "verificationToken", token));
    }

    private ResultActions json(String url, Map<String, String> body) throws Exception {
        return mockMvc.perform(post(url).contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }

    private String sentCode() {
        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(smsGateway, atLeastOnce()).send(eq(PHONE), text.capture());
        Matcher matcher = Pattern.compile("\\d{6}").matcher(text.getValue());
        assertThat(matcher.find()).isTrue();
        return matcher.group();
    }

    private String tokenFrom(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString())
                .get("verificationToken").asText();
    }

    private PhoneVerificationEntity entry() {
        return repository.findAll().stream().filter(v -> v.getPhoneNumber().equals(PHONE)).findFirst().orElseThrow();
    }

    private void change(Consumer<PhoneVerificationEntity> change) {
        PhoneVerificationEntity entry = entry();
        change.accept(entry);
        repository.save(entry);
    }

    private static String email() {
        return UUID.randomUUID() + "@test.pl";
    }
}
