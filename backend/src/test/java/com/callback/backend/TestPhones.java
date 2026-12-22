package com.callback.backend;

import com.callback.backend.infrastructure.persistence.entity.PhoneVerificationEntity;
import com.callback.backend.infrastructure.persistence.repository.PhoneVerificationJpaRepository;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.UUID;

/** Potwierdzony numer do rejestracji w testach, które nie dotyczą samego potwierdzania. */
public final class TestPhones {

    public static final String PHONE = "+48600100200";

    private TestPhones() {
    }

    public static String verifiedToken(MockMvc mockMvc) throws Exception {
        PhoneVerificationJpaRepository repository = mockMvc.getDispatcherServlet().getWebApplicationContext()
                .getBean(PhoneVerificationJpaRepository.class);
        OffsetDateTime now = OffsetDateTime.now();
        PhoneVerificationEntity entry = repository.findAll().stream()
                .filter(v -> v.getPhoneNumber().equals(PHONE)).findFirst()
                .orElseGet(() -> PhoneVerificationEntity.builder().phoneNumber(PHONE).build());
        String token = UUID.randomUUID().toString();
        entry.setLastSentAt(now);
        entry.setWindowStart(now);
        entry.setTokenHash(HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8))));
        entry.setTokenExpiresAt(now.plusHours(1));
        repository.save(entry);
        return token;
    }
}
