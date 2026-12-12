package com.callback.backend.application.service;

import com.callback.backend.application.dto.NotificationRuleView;
import com.callback.backend.application.dto.UpdateNotificationRuleRequest;
import com.callback.backend.common.exception.InvalidFieldException;
import com.callback.backend.common.exception.NotFoundException;
import com.callback.backend.domain.model.NotificationRule;
import com.callback.backend.domain.model.PriorityLevel;
import com.callback.backend.infrastructure.persistence.entity.NotificationRuleEntity;
import com.callback.backend.infrastructure.persistence.entity.UserEntity;
import com.callback.backend.infrastructure.persistence.repository.NotificationRuleJpaRepository;
import com.callback.backend.infrastructure.persistence.repository.UserJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Reguły powiadomień per poziom (P1-6, READAI §8.1). W bazie są tylko poziomy zmienione przez użytkownika;
 * reszta to wartości domyślne z {@link NotificationRule#defaultFor}.
 */
@Service
@RequiredArgsConstructor
public class NotificationRuleService {

    private final NotificationRuleJpaRepository ruleRepository;
    private final UserJpaRepository userRepository;

    /** Reguła do wysyłki pusha. */
    @Transactional(readOnly = true)
    public NotificationRule ruleFor(UUID userId, PriorityLevel level) {
        return ruleRepository.findByUserIdAndLevel(userId, level)
                .map(NotificationRuleEntity::toRule)
                .orElseGet(() -> NotificationRule.defaultFor(level));
    }

    /** Wszystkie cztery poziomy, od CRITICAL do LOW. */
    @Transactional(readOnly = true)
    public List<NotificationRuleView> rules(String userEmail) {
        Map<PriorityLevel, NotificationRuleEntity> custom = ruleRepository.findAllByUserId(user(userEmail).getId())
                .stream()
                .collect(Collectors.toMap(NotificationRuleEntity::getLevel, Function.identity()));
        return Arrays.stream(PriorityLevel.values())
                .map(level -> custom.containsKey(level)
                        ? NotificationRuleView.of(custom.get(level).toRule(), true)
                        : NotificationRuleView.of(NotificationRule.defaultFor(level), false))
                .toList();
    }

    @Transactional
    public NotificationRuleView update(String userEmail, PriorityLevel level, UpdateNotificationRuleRequest request) {
        if (request.overrideDnd() && !NotificationRule.dndAllowed(level)) {
            throw new InvalidFieldException("overrideDnd",
                    "Omijanie trybu „Nie przeszkadzać” jest możliwe tylko dla poziomów CRITICAL i HIGH");
        }
        UserEntity user = user(userEmail);
        NotificationRuleEntity entity = ruleRepository.findByUserIdAndLevel(user.getId(), level)
                .orElseGet(() -> NotificationRuleEntity.builder().user(user).level(level).build());
        entity.setSound(request.sound());
        entity.setVibration(request.vibration());
        entity.setOverrideDnd(request.overrideDnd());
        return NotificationRuleView.of(ruleRepository.save(entity).toRule(), true);
    }

    /** Powrót do wartości domyślnych dla poziomu; idempotentne. */
    @Transactional
    public NotificationRuleView reset(String userEmail, PriorityLevel level) {
        ruleRepository.findByUserIdAndLevel(user(userEmail).getId(), level).ifPresent(ruleRepository::delete);
        return NotificationRuleView.of(NotificationRule.defaultFor(level), false);
    }

    private UserEntity user(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new NotFoundException("Nie znaleziono użytkownika."));
    }
}