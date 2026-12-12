package com.callback.backend.infrastructure.persistence.repository;

import com.callback.backend.common.security.UserPrincipal;
import com.callback.backend.infrastructure.persistence.entity.UserEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserJpaRepository extends JpaRepository<UserEntity, UUID> {

    Optional<UserEntity> findByEmail(String email);

    boolean existsByEmail(String email);

    /**
     * Zalogowany użytkownik dla filtra JWT (P2-3): jedno zapytanie po kluczu głównym, bez ładowania encji.
     * Pusty wynik = konto usunięte, token odrzucony.
     */
    @Query("select new com.callback.backend.common.security.UserPrincipal(u.id, u.email, u.role) "
            + "from UserEntity u where u.id = :id")
    Optional<UserPrincipal> findPrincipalById(@Param("id") UUID id);
}