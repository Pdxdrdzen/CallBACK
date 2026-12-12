package com.callback.backend;

import com.callback.backend.infrastructure.messaging.OutboxEventPublisher;
import com.callback.backend.infrastructure.persistence.entity.UserEntity;
import com.callback.backend.infrastructure.persistence.repository.UserJpaRepository;
import com.callback.backend.infrastructure.security.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** P2-3: filtr JWT przyjmuje tylko token z userId istniejącego użytkownika. */
@SpringBootTest
@AutoConfigureMockMvc
class JwtFilterTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;
    @Autowired private UserJpaRepository userRepository;

    @Value("${application.security.jwt.secret-key}")
    private String secret;

    @MockitoBean private OutboxEventPublisher outboxEventPublisher;

    @Test
    void tokenOfExistingUserWorksAndPrincipalIsCurrentEmail() throws Exception {
        UserEntity user = newUser();

        mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + jwtService.generateToken(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(user.getEmail()));
    }

    @Test
    void tokenOfDeletedUserIsRejected() throws Exception {
        UserEntity user = newUser();
        String token = jwtService.generateToken(user);
        userRepository.delete(user);

        mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void signedTokenForUnknownUserIdIsRejected() throws Exception {
        UserEntity ghost = new UserEntity();
        ghost.setId(UUID.randomUUID());
        ghost.setEmail("duch@test.pl");

        mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + jwtService.generateToken(ghost)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void legacyEmailSubjectTokenIsRejected() throws Exception {
        UserEntity user = newUser();
        String legacy = Jwts.builder().subject(user.getEmail())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8))).compact();

        mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + legacy))
                .andExpect(status().isUnauthorized());
    }

    private UserEntity newUser() {
        return userRepository.save(UserEntity.builder()
                .email(UUID.randomUUID() + "@test.pl").passwordHash("x").role("STANDARD").build());
    }
}
