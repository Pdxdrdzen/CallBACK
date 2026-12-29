package com.callback.backend.infrastructure.web;

import com.callback.backend.infrastructure.messaging.OutboxEventPublisher;
import com.callback.backend.infrastructure.persistence.entity.UserEntity;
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

import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Błędy samego żądania HTTP mają dawać właściwy kod 4xx z czytelnym komunikatem, a nie 500.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ApiExceptionHandlerTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserJpaRepository userRepository;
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
    }

    @Test
    void unknownAddressGives404() throws Exception {
        mockMvc.perform(post("/api/v1/nie-ma-takiego-adresu").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Nie znaleziono zasobu"));
    }

    @Test
    void wrongMethodGives405WithAllowedMethods() throws Exception {
        mockMvc.perform(delete("/api/v1/users/me").header("Authorization", token))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", containsString("GET")))
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    void nonJsonBodyGives415() throws Exception {
        mockMvc.perform(post("/api/v1/ingestion/events").header("Authorization", token)
                        .contentType(MediaType.TEXT_PLAIN).content("pomocy"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.message").value("Oczekiwano danych w formacie JSON"));
    }

    @Test
    void existingEndpointStillWorks() throws Exception {
        mockMvc.perform(get("/api/v1/users/me").header("Authorization", token))
                .andExpect(status().isOk());
    }
}