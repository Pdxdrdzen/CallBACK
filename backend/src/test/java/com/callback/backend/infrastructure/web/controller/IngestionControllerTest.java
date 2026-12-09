package com.callback.backend.infrastructure.web.controller;

import com.callback.backend.infrastructure.messaging.OutboxEventPublisher;
import com.callback.backend.infrastructure.persistence.entity.UserEntity;
import com.callback.backend.infrastructure.persistence.repository.IncomingMessageJpaRepository;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P0-3: odbiorca zdarzenia to zawsze właściciel tokena, a nie użytkownik wskazany w JSON-ie.
 */
@SpringBootTest
@AutoConfigureMockMvc
class IngestionControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserJpaRepository userRepository;
    @Autowired
    private IncomingMessageJpaRepository messageRepository;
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
    }

    private UserEntity saveUser() {
        return userRepository.save(UserEntity.builder()
                .email(UUID.randomUUID() + "@test.pl")
                .passwordHash("x")
                .role("STANDARD")
                .build());
    }

    private String bearer(UserEntity user) {
        return "Bearer " + jwtService.generateToken(user);
    }

    @Test
    void messageGoesToTokenOwnerEvenIfJsonNamesSomeoneElse() throws Exception {
        String body = """
                {"recipientUserId":"%s","senderIdentifier":"600100300","rawContent":"Zadzwoń pilnie"}
                """.formatted(bob.getId());

        mockMvc.perform(post("/api/v1/ingestion/messages")
                        .header("Authorization", bearer(alice))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());

        assertEquals(1, messageRepository.findAllByRecipientUserIdOrderByCreatedAtDesc(alice.getId()).size());
        assertTrue(messageRepository.findAllByRecipientUserIdOrderByCreatedAtDesc(bob.getId()).isEmpty());
    }

    @Test
    void withoutTokenNothingIsSaved() throws Exception {
        String body = """
                {"recipientUserId":"%s","senderIdentifier":"600100300","rawContent":"Zadzwoń pilnie"}
                """.formatted(bob.getId());

        mockMvc.perform(post("/api/v1/ingestion/messages")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().is4xxClientError());

        assertTrue(messageRepository.findAllByRecipientUserIdOrderByCreatedAtDesc(bob.getId()).isEmpty());
    }

    @Test
    void missingSenderIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/ingestion/messages")
                        .header("Authorization", bearer(alice))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rawContent\":\"Zadzwoń pilnie\"}"))
                .andExpect(status().isBadRequest());

        assertTrue(messageRepository.findAllByRecipientUserIdOrderByCreatedAtDesc(alice.getId()).isEmpty());
    }
}