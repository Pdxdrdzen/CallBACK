package com.callback.backend.application.auth;

import com.callback.backend.common.exception.InvalidRefreshTokenException;
import com.callback.backend.infrastructure.persistence.entity.RefreshTokenEntity;
import com.callback.backend.infrastructure.persistence.entity.UserEntity;
import com.callback.backend.infrastructure.persistence.repository.RefreshTokenJpaRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Refresh tokeny z rotacją (P1-8).
 *
 * <ul>
 *   <li>Token to 256 losowych bitów; w bazie jest tylko jego skrót SHA-256.</li>
 *   <li>Każde odświeżenie zużywa token i wydaje nowy z tej samej rodziny (rotacja).</li>
 *   <li>Ponowne użycie zużytego tokenu oznacza, że ktoś go skopiował – cała rodzina jest unieważniana,
 *       więc i złodziej, i właściciel muszą zalogować się ponownie.</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final RefreshTokenJpaRepository repository;
    private final RefreshTokenProperties properties;
    private final Clock clock;

    /** Wynik rotacji: nowy token (jawny, do odpowiedzi) i właściciel. */
    public record Issued(String token, UserEntity user) {
    }

    /** Nowa rodzina tokenów – po rejestracji i logowaniu. */
    @Transactional
    public String issue(UserEntity user) {
        return create(user, UUID.randomUUID()).token();
    }

    /**
     * Zużywa token i wydaje następny. Ponowne użycie unieważnia rodzinę; ta zmiana jest zapisywana
     * mimo wyjątku (noRollbackFor), inaczej rollback cofnąłby unieważnienie.
     */
    @Transactional(noRollbackFor = InvalidRefreshTokenException.class)
    public Issued rotate(String token) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        RefreshTokenEntity current = repository.findByTokenHashForUpdate(hash(token))
                .orElseThrow(InvalidRefreshTokenException::new);

        if (current.isRevoked()) {
            if (current.getReplacedById() != null) {
                int revoked = repository.revokeFamily(current.getFamilyId(), now);
                log.warn("Ponowne użycie zużytego refresh tokenu (rodzina {}) – unieważniono {} tokenów",
                        current.getFamilyId(), revoked);
            }
            throw new InvalidRefreshTokenException();
        }
        if (!current.getExpiresAt().isAfter(now)) {
            throw new InvalidRefreshTokenException();
        }

        Created next = create(current.getUser(), current.getFamilyId());
        current.setRevokedAt(now);
        current.setReplacedById(next.entity().getId());
        return new Issued(next.token(), current.getUser());
    }

    /** Wylogowanie: unieważnia całą rodzinę tokenu (to urządzenie). Nieznany token – bez błędu. */
    @Transactional
    public void revoke(String token) {
        repository.findByTokenHashForUpdate(hash(token))
                .ifPresent(t -> repository.revokeFamily(t.getFamilyId(), OffsetDateTime.now(clock)));
    }

    public long ttlSeconds() {
        return properties.ttl().toSeconds();
    }

    /** Raz na godzinę usuwa tokeny wygasłe ponad dobę temu (doba zapasu na wykrycie ponownego użycia). */
    @Scheduled(fixedDelayString = "${application.security.refresh-token.cleanup-delay-ms:3600000}")
    @Transactional(propagation = Propagation.REQUIRED)
    public void deleteExpired() {
        int deleted = repository.deleteExpiredBefore(OffsetDateTime.now(clock).minusDays(1));
        if (deleted > 0) {
            log.info("Usunięto {} wygasłych refresh tokenów", deleted);
        }
    }

    private record Created(String token, RefreshTokenEntity entity) {
    }

    private Created create(UserEntity user, UUID family) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        OffsetDateTime now = OffsetDateTime.now(clock);
        RefreshTokenEntity entity = repository.save(RefreshTokenEntity.builder()
                .user(user)
                .tokenHash(hash(token))
                .familyId(family)
                .createdAt(now)
                .expiresAt(now.plus(properties.ttl()))
                .build());
        return new Created(token, entity);
    }

    static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Brak SHA-256", e);
        }
    }
}
