package com.callback.backend.application.auth;

import com.callback.backend.application.dto.PhoneCodeResponse;
import com.callback.backend.application.dto.PhoneVerifiedResponse;
import com.callback.backend.common.exception.InvalidFieldException;
import com.callback.backend.common.exception.TooManyRequestsException;
import com.callback.backend.common.phone.PhoneNumbers;
import com.callback.backend.infrastructure.persistence.entity.PhoneVerificationEntity;
import com.callback.backend.infrastructure.persistence.repository.PhoneVerificationJpaRepository;
import com.callback.backend.infrastructure.sms.SmsGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Base64;

/**
 * Potwierdzanie numeru telefonu kodem SMS przed rejestracją (P1-17).
 *
 * <ol>
 *   <li>{@link #sendCode} wysyła 6-cyfrowy kod,</li>
 *   <li>{@link #verify} zamienia poprawny kod na jednorazowy token,</li>
 *   <li>{@link #consume} przy rejestracji zużywa token i oddaje potwierdzony numer.</li>
 * </ol>
 *
 * <p>Numer konta pochodzi z tokenu, nie z formularza, więc nie da się potwierdzić jednego numeru,
 * a założyć konta na inny.
 */
@Service
@RequiredArgsConstructor
public class PhoneVerificationService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Duration DAY = Duration.ofDays(1);

    private final PhoneVerificationJpaRepository repository;
    private final PhoneVerificationProperties properties;
    private final PasswordEncoder passwordEncoder;
    private final SmsGateway smsGateway;
    private final Clock clock;

    /** Nieudana wysyłka SMS-a wycofuje transakcję, więc nie zużywa limitu numeru. */
    @Transactional
    public PhoneCodeResponse sendCode(String rawPhone) {
        String phone = PhoneNumbers.requireMobile(rawPhone);
        OffsetDateTime now = OffsetDateTime.now(clock);
        PhoneVerificationEntity entry = repository.findByPhoneForUpdate(phone).orElse(null);

        if (entry == null) {
            entry = PhoneVerificationEntity.builder().phoneNumber(phone).windowStart(now).build();
        } else {
            rejectBefore(entry.getLastSentAt().plus(properties.resendAfter()), now);
            OffsetDateTime windowEnd = entry.getWindowStart().plus(DAY);
            if (!windowEnd.isAfter(now)) {
                entry.setWindowStart(now);
                entry.setSentInWindow(0);
            } else if (entry.getSentInWindow() >= properties.maxPerDay()) {
                rejectBefore(windowEnd, now);
            }
        }

        String code = "%06d".formatted(RANDOM.nextInt(1_000_000));
        entry.setCodeHash(passwordEncoder.encode(code));
        entry.setCodeExpiresAt(now.plus(properties.codeTtl()));
        entry.setAttempts(0);
        entry.setLastSentAt(now);
        entry.setSentInWindow(entry.getSentInWindow() + 1);
        entry.setTokenHash(null);
        entry.setTokenExpiresAt(null);
        repository.saveAndFlush(entry);

        smsGateway.send(phone, "CallBACK: Twój kod to " + code + ". Nie podawaj go nikomu.");
        return new PhoneCodeResponse(phone, properties.resendAfter().toSeconds(), properties.codeTtl().toSeconds());
    }

    /** Błędna próba musi zostać zapisana mimo wyjątku, inaczej limit prób by nie działał. */
    @Transactional(noRollbackFor = InvalidFieldException.class)
    public PhoneVerifiedResponse verify(String rawPhone, String code) {
        String phone = PhoneNumbers.requireMobile(rawPhone);
        OffsetDateTime now = OffsetDateTime.now(clock);
        PhoneVerificationEntity entry = repository.findByPhoneForUpdate(phone).orElse(null);

        if (entry == null || entry.getCodeHash() == null || !entry.getCodeExpiresAt().isAfter(now)
                || entry.getAttempts() >= properties.maxAttempts()) {
            throw new InvalidFieldException("code", "Ten kod już nie działa. Wyślij nowy.");
        }
        if (!passwordEncoder.matches(code, entry.getCodeHash())) {
            entry.setAttempts(entry.getAttempts() + 1);
            throw new InvalidFieldException("code", entry.getAttempts() >= properties.maxAttempts()
                    ? "Za dużo błędnych prób. Wyślij nowy kod."
                    : "Nieprawidłowy kod. Sprawdź SMS i spróbuj ponownie.");
        }

        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        entry.setCodeHash(null);
        entry.setTokenHash(RefreshTokenService.hash(token));
        entry.setTokenExpiresAt(now.plus(properties.tokenTtl()));
        return new PhoneVerifiedResponse(token, properties.tokenTtl().toSeconds());
    }

    /** Działa w transakcji rejestracji: jeśli konto nie powstanie, token zostaje do ponownej próby. */
    @Transactional
    public String consume(String token) {
        PhoneVerificationEntity entry = repository.findByTokenHashForUpdate(RefreshTokenService.hash(token))
                .filter(v -> v.getTokenExpiresAt().isAfter(OffsetDateTime.now(clock)))
                .orElseThrow(() -> new InvalidFieldException("verificationToken",
                        "Potwierdzenie numeru wygasło. Potwierdź numer jeszcze raz."));
        entry.setTokenHash(null);
        entry.setTokenExpiresAt(null);
        return entry.getPhoneNumber();
    }

    /** Numery osób, które nie dokończyły rejestracji, nie zostają w bazie dłużej niż to potrzebne do limitu dobowego. */
    @Scheduled(fixedDelayString = "${callback.phone-verification.cleanup-delay-ms:3600000}")
    @Transactional
    public void deleteOld() {
        repository.deleteLastSentBefore(OffsetDateTime.now(clock).minus(DAY));
    }

    private static void rejectBefore(OffsetDateTime allowedAt, OffsetDateTime now) {
        if (allowedAt.isAfter(now)) {
            throw new TooManyRequestsException(Duration.between(now, allowedAt).toSeconds() + 1);
        }
    }
}
