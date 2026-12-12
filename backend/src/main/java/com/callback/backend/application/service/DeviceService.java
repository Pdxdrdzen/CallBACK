package com.callback.backend.application.service;

import com.callback.backend.common.exception.NotFoundException;
import com.callback.backend.infrastructure.persistence.entity.UserDeviceEntity;
import com.callback.backend.infrastructure.persistence.entity.UserEntity;
import com.callback.backend.infrastructure.persistence.repository.UserDeviceJpaRepository;
import com.callback.backend.infrastructure.persistence.repository.UserJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;

/**
 * Rejestracja tokenów FCM (P1-5). Aplikacja wysyła token po zalogowaniu i przy każdej jego zmianie,
 * a przy wylogowaniu go wyrejestrowuje.
 */
@Service
@RequiredArgsConstructor
public class DeviceService {

    private final UserDeviceJpaRepository deviceRepository;
    private final UserJpaRepository userRepository;
    private final Clock clock;

    /**
     * Ten sam token zgłoszony ponownie tylko odświeża {@code lastSeenAt}. Token zgłoszony przez innego
     * użytkownika (zmiana konta na tym samym telefonie) przechodzi na niego – poprzedni właściciel nie dostaje
     * już pushy na ten telefon.
     */
    @Transactional
    public void register(String userEmail, String token) {
        UserEntity user = user(userEmail);
        OffsetDateTime now = OffsetDateTime.now(clock);
        UserDeviceEntity device = deviceRepository.findByFcmToken(token)
                .orElseGet(() -> UserDeviceEntity.builder().fcmToken(token).build());
        device.setUser(user);
        device.setLastSeenAt(now);
        deviceRepository.save(device);
    }

    /** Wylogowanie; idempotentne – nieznany albo cudzy token niczego nie zmienia. */
    @Transactional
    public void unregister(String userEmail, String token) {
        deviceRepository.deleteByFcmTokenAndUserId(token, user(userEmail).getId());
    }

    private UserEntity user(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new NotFoundException("Nie znaleziono użytkownika."));
    }
}