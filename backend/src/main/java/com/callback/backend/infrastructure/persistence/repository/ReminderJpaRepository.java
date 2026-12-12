package com.callback.backend.infrastructure.persistence.repository;

import com.callback.backend.domain.model.ReminderStatus;
import com.callback.backend.infrastructure.persistence.entity.ReminderEntity;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReminderJpaRepository extends JpaRepository<ReminderEntity, UUID> {

    /**
     * Otwarte przypomnienie osoby, zablokowane do końca transakcji: nowe zdarzenie, monitor i odpowiedź
     * użytkownika zmieniają ten sam wiersz po kolei, a nie równocześnie.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM ReminderEntity r WHERE r.user.id = :userId AND r.personKey = :personKey "
            + "AND r.status = com.callback.backend.domain.model.ReminderStatus.OPEN")
    Optional<ReminderEntity> findOpenForUpdate(@Param("userId") UUID userId, @Param("personKey") String personKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM ReminderEntity r WHERE r.id = :id AND r.user.id = :userId")
    Optional<ReminderEntity> findForUpdate(@Param("id") UUID id, @Param("userId") UUID userId);

    List<ReminderEntity> findAllByUserIdAndStatusOrderByLastEventAtDesc(UUID userId, ReminderStatus status);

    /**
     * Otwarte przypomnienia z minionym terminem. SKIP LOCKED: kilka instancji backendu nie weźmie
     * tego samego wiersza, tak jak przy Outbox.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
    @Query("SELECT r FROM ReminderEntity r WHERE r.status = com.callback.backend.domain.model.ReminderStatus.OPEN "
            + "AND r.nextReminderAt <= :now ORDER BY r.nextReminderAt ASC")
    List<ReminderEntity> findDue(@Param("now") OffsetDateTime now, Pageable pageable);
}