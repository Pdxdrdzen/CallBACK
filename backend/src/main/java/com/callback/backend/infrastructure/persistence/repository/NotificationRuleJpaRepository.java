package com.callback.backend.infrastructure.persistence.repository;

import com.callback.backend.domain.model.PriorityLevel;
import com.callback.backend.infrastructure.persistence.entity.NotificationRuleEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NotificationRuleJpaRepository extends JpaRepository<NotificationRuleEntity, UUID> {

    List<NotificationRuleEntity> findAllByUserId(UUID userId);

    Optional<NotificationRuleEntity> findByUserIdAndLevel(UUID userId, PriorityLevel level);
}