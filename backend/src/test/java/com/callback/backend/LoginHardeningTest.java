package com.callback.backend;

import com.callback.backend.common.text.Emails;
import com.callback.backend.infrastructure.messaging.OutboxEventPublisher;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** P2-2: logowanie w stałym czasie; P2-4: e-maile małymi literami. */
@SpringBootTest
@AutoConfigureMockMvc
class LoginHardeningTest {

    private static final String PASSWORD = "Haslo12345!";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @MockitoSpyBean private PasswordEncoder passwordEncoder;
    @MockitoBean private OutboxEventPublisher outboxEventPublisher;

    @Test
    void emailIsStoredLowercaseAndLoginIgnoresCase() throws Exception {
        String local = "Jan.Kowalski." + UUID.randomUUID().toString().substring(0, 8);
        String mixed = local + "@Example.PL";
        String lower = Emails.normalize(mixed);

        String token = accessToken(register(mixed).andExpect(status().isOk()));
        mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.email").value(lower));

        login(lower, PASSWORD).andExpect(status().isOk());
        login(mixed.toUpperCase(), PASSWORD).andExpect(status().isOk());

        register(lower).andExpect(status().isConflict()).andExpect(jsonPath("$.fields.email").exists());
        register(mixed.toUpperCase()).andExpect(status().isConflict());
    }

    @Test
    void unknownEmailStillRunsBcrypt() throws Exception {
        clearInvocations(passwordEncoder);

        login("nikt-" + UUID.randomUUID() + "@test.pl", "dowolne-haslo").andExpect(status().isUnauthorized());

        verify(passwordEncoder, times(1)).matches(eq("dowolne-haslo"), anyString());
    }

    @Test
    void unknownEmailTakesAboutAsLongAsWrongPassword() throws Exception {
        String email = UUID.randomUUID() + "@test.pl";
        register(email).andExpect(status().isOk());
        login(email, "rozgrzewka").andExpect(status().isUnauthorized());

        long wrongPassword = 0;
        long unknownEmail = 0;
        for (int i = 0; i < 3; i++) {
            long start = System.nanoTime();
            login(email, "zle-haslo").andExpect(status().isUnauthorized());
            wrongPassword += System.nanoTime() - start;

            start = System.nanoTime();
            login("nikt-" + UUID.randomUUID() + "@test.pl", "zle-haslo").andExpect(status().isUnauthorized());
            unknownEmail += System.nanoTime() - start;
        }

        // Bez atrapy nieznany e-mail odpowiadał w kilka ms, a złe hasło w ~250 ms (BCrypt, koszt 12).
        assertThat(unknownEmail).isGreaterThan(wrongPassword / 2);
    }

    @Test
    void normalizeTrimsAndLowercases() {
        assertThat(Emails.normalize("  Jan@Example.PL ")).isEqualTo("jan@example.pl");
        assertThat(Emails.normalize("IGOR@X.PL")).isEqualTo("igor@x.pl");
        assertThat(Emails.normalize(null)).isNull();
    }

    private ResultActions register(String email) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\",\"verificationToken\":\"%s\"}".formatted(email, PASSWORD, TestPhones.verifiedToken(mockMvc))));
    }

    private ResultActions login(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)));
    }

    private String accessToken(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString()).get("accessToken").asText();
    }
}
