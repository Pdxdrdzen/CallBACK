package com.callback.backend.infrastructure.persistence.repository;

import com.callback.backend.infrastructure.persistence.entity.UserDeviceEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserDeviceJpaRepository extends JpaRepository<UserDeviceEntity, UUID> {

    Optional<UserDeviceEntity> findByFcmToken(String fcmToken);

    List<UserDeviceEntity> findAllByUserId(UUID userId);

    @Modifying
    @Query("DELETE FROM UserDeviceEntity d WHERE d.fcmToken = :token")
    int deleteByFcmToken(@Param("token") String token);

    @Modifying
    @Query("DELETE FROM UserDeviceEntity d WHERE d.fcmToken = :token AND d.user.id = :userId")
    int deleteByFcmTokenAndUserId(@Param("token") String token, @Param("userId") UUID userId);
}