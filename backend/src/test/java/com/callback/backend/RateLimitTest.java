package com.callback.backend;

import com.callback.backend.infrastructure.messaging.OutboxEventPublisher;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** P2-1: limit prób na logowaniu, rejestracji, odświeżeniu (na IP) i zdarzeniach (na użytkownika). */
@SpringBootTest(properties = {
        "callback.rate-limit.enabled=true",
        "callback.rate-limit.login.capacity=3",
        "callback.rate-limit.login.period=1h",
        "callback.rate-limit.register.capacity=4",
        "callback.rate-limit.register.period=1h",
        "callback.rate-limit.refresh.capacity=2",
        "callback.rate-limit.refresh.period=1h",
        "callback.rate-limit.events.capacity=2",
        "callback.rate-limit.events.period=1h"
})
@AutoConfigureMockMvc
class RateLimitTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @MockitoBean private OutboxEventPublisher outboxEventPublisher;

    @Test
    void loginIsLimitedPerIpWith429AndRetryAfter() throws Exception {
        String ip = "10.0.0.1";
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(from(ip, post("/api/v1/auth/login"), "{\"email\":\"nikt@test.pl\",\"password\":\"zle-haslo\"}"))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(from(ip, post("/api/v1/auth/login"), "{\"email\":\"nikt@test.pl\",\"password\":\"zle-haslo\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.message").exists());

        // Inny adres ma własny limit.
        mockMvc.perform(from("10.0.0.2", post("/api/v1/auth/login"), "{\"email\":\"nikt@test.pl\",\"password\":\"zle-haslo\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refreshIsLimitedPerIp() throws Exception {
        String ip = "10.0.1.1";
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(from(ip, post("/api/v1/auth/refresh"), "{\"refreshToken\":\"x\"}"))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(from(ip, post("/api/v1/auth/refresh"), "{\"refreshToken\":\"x\"}"))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void eventsAreLimitedPerUserNotPerIp() throws Exception {
        String ip = "10.0.2.1";
        String alice = register(ip);
        String bob = register(ip);

        for (int i = 0; i < 2; i++) {
            mockMvc.perform(from(ip, post("/api/v1/ingestion/events"), event()).header("Authorization", alice))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(from(ip, post("/api/v1/ingestion/events"), event()).header("Authorization", alice))
                .andExpect(status().isTooManyRequests());

        // Ten sam adres, inny użytkownik – własny limit.
        mockMvc.perform(from(ip, post("/api/v1/ingestion/events"), event()).header("Authorization", bob))
                .andExpect(status().isOk());
    }

    @Test
    void otherEndpointsAreNotLimited() throws Exception {
        String ip = "10.0.3.1";
        String token = register(ip);
        for (int i = 0; i < 10; i++) {
            mockMvc.perform(get("/api/v1/reminders").header("Authorization", token)
                            .with(r -> { r.setRemoteAddr(ip); return r; }))
                    .andExpect(status().isOk());
        }
    }

    private String register(String ip) throws Exception {
        String body = mockMvc.perform(from(ip, post("/api/v1/auth/register"),
                        "{\"email\":\"%s@test.pl\",\"password\":\"Haslo12345!\",\"verificationToken\":\"%s\"}"
                                .formatted(UUID.randomUUID(), TestPhones.verifiedToken(mockMvc))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + objectMapper.readTree(body).get("accessToken").asText();
    }

    private static String event() {
        return "{\"eventId\":\"%s\",\"type\":\"SMS\",\"sender\":\"600999888\",\"content\":\"hej\",\"occurredAt\":\"%s\"}"
                .formatted(UUID.randomUUID(), Instant.now());
    }

    private static MockHttpServletRequestBuilder from(String ip, MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body)
                .with(r -> { r.setRemoteAddr(ip); return r; });
    }
}
