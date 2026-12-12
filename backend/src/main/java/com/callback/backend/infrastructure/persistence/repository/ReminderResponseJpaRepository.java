package com.callback.backend.infrastructure.persistence.repository;

import com.callback.backend.infrastructure.persistence.entity.ReminderResponseEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ReminderResponseJpaRepository extends JpaRepository<ReminderResponseEntity, UUID> {

    List<ReminderResponseEntity> findAllByReminderIdOrderByRespondedAtAsc(UUID reminderId);
}