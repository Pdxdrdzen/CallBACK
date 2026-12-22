package com.callback.backend.infrastructure.web;

import com.callback.backend.TestPhones;
import com.callback.backend.infrastructure.messaging.OutboxEventPublisher;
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

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P1-7: kody błędów przez prawdziwe API – 400 dane, 401 logowanie, 404 brak lub cudzy rekord, 409 duplikat.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ErrorStatusCodesTest {

    private static final String PASSWORD = "Haslo12345!";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private OutboxEventPublisher outboxEventPublisher;

    private String email;
    private String token;

    @BeforeEach
    void setUp() throws Exception {
        email = UUID.randomUUID() + "@test.pl";
        token = register(email);
    }

    private String register(String address) throws Exception {
        String body = mockMvc.perform(json(post("/api/v1/auth/register"), null,
                        """
                        {"email":"%s","password":"%s","verificationToken":"%s"}
                        """.formatted(address, PASSWORD, TestPhones.verifiedToken(mockMvc))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + objectMapper.readTree(body).get("accessToken").asText();
    }

    private static org.springframework.test.web.servlet.RequestBuilder json(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request, String auth, String body) {
        if (auth != null) {
            request.header("Authorization", auth);
        }
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private ResultActions createContact(String auth, String phone) throws Exception {
        return mockMvc.perform(json(post("/api/v1/contacts"), auth,
                """
                {"name":"Babcia","phoneNumber":"%s","priorityRole":"CRITICAL"}
                """.formatted(phone)));
    }

    private String contactId(ResultActions created) throws Exception {
        return objectMapper.readTree(created.andReturn().getResponse().getContentAsString()).get("id").asText();
    }

    @Test
    void duplicateContactNumberGives409UnderPhoneField() throws Exception {
        createContact(token, "600100300").andExpect(status().isCreated());

        createContact(token, "+48 600 100 300")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.fields.phoneNumber").exists());
    }

    @Test
    void missingContactGives404() throws Exception {
        mockMvc.perform(delete("/api/v1/contacts/" + UUID.randomUUID()).header("Authorization", token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Nie znaleziono kontaktu"));
    }

    @Test
    void someoneElsesContactGivesTheSame404AsMissingOne() throws Exception {
        String id = contactId(createContact(token, "600100301").andExpect(status().isCreated()));
        String stranger = register(UUID.randomUUID() + "@test.pl");

        mockMvc.perform(delete("/api/v1/contacts/" + id).header("Authorization", stranger))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Nie znaleziono kontaktu"));
        mockMvc.perform(json(put("/api/v1/contacts/" + id), stranger,
                        "{\"name\":\"X\",\"phoneNumber\":\"600100399\",\"priorityRole\":\"LOW\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void duplicateKeywordGives409AndMissingKeywordGives404() throws Exception {
        mockMvc.perform(json(post("/api/v1/keywords/create"), token, "{\"keyword\":\"pomóż\",\"level\":\"HIGHEST\"}"))
                .andExpect(status().is2xxSuccessful());

        mockMvc.perform(json(post("/api/v1/keywords/create"), token, "{\"keyword\":\"POMOZ\",\"level\":\"HIGH\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.fields.keyword").exists());
        mockMvc.perform(delete("/api/v1/keywords/" + UUID.randomUUID()).header("Authorization", token))
                .andExpect(status().isNotFound());
    }

    @Test
    void duplicateEmailAtRegistrationGives409UnderEmailField() throws Exception {
        mockMvc.perform(json(post("/api/v1/auth/register"), null,
                        """
                        {"email":"%s","password":"%s","verificationToken":"%s"}
                        """.formatted(email, PASSWORD, TestPhones.verifiedToken(mockMvc))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.fields.email").exists());
    }

    @Test
    void wrongPasswordAndUnknownEmailGiveTheSame401() throws Exception {
        String message = "Nieprawidłowy adres email lub hasło.";

        mockMvc.perform(json(post("/api/v1/auth/login"), null,
                        "{\"email\":\"%s\",\"password\":\"zlehaslo123\"}".formatted(email)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value(message));
        mockMvc.perform(json(post("/api/v1/auth/login"), null,
                        "{\"email\":\"nikt-%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value(message));
    }

    @Test
    void invalidDataStillGives400() throws Exception {
        createContact(token, "abc")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.phoneNumber").exists());
    }
}