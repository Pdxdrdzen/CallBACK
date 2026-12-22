package com.callback.backend.infrastructure.persistence.repository;

import com.callback.backend.infrastructure.persistence.entity.PhoneVerificationEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

public interface PhoneVerificationJpaRepository extends JpaRepository<PhoneVerificationEntity, UUID> {

    /** Blokada wiersza: równoległe próby nie ominą limitu prób ani wysyłek. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from PhoneVerificationEntity v where v.phoneNumber = :phone")
    Optional<PhoneVerificationEntity> findByPhoneForUpdate(@Param("phone") String phone);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from PhoneVerificationEntity v where v.tokenHash = :hash")
    Optional<PhoneVerificationEntity> findByTokenHashForUpdate(@Param("hash") String hash);

    @Modifying
    @Query("delete from PhoneVerificationEntity v where v.lastSentAt < :before")
    int deleteLastSentBefore(@Param("before") OffsetDateTime before);
}
