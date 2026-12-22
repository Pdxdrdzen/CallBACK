package com.callback.backend.application.service.impl;

import com.callback.backend.common.exception.NotFoundException;
import com.callback.backend.application.dto.UpdateProfileRequest;
import com.callback.backend.application.dto.UserProfileResponse;
import com.callback.backend.infrastructure.persistence.entity.UserEntity;
import com.callback.backend.infrastructure.persistence.repository.UserJpaRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UserProfileServiceImplTest {

    private final UserJpaRepository repository = mock(UserJpaRepository.class);
    private final UserProfileServiceImpl service = new UserProfileServiceImpl(repository);

    @Test
    void returnsEmailAndPhone() {
        UserEntity user = UserEntity.builder().email("a@b.pl").phoneNumber("+48600100200").build();
        when(repository.findByEmail("a@b.pl")).thenReturn(Optional.of(user));

        UserProfileResponse profile = service.getProfile("a@b.pl");

        assertEquals("a@b.pl", profile.email());
        assertEquals("+48600100200", profile.phoneNumber());
    }

    @Test
    void accountWithoutPhoneGivesNull() {
        UserEntity user = UserEntity.builder().email("a@b.pl").build();
        when(repository.findByEmail("a@b.pl")).thenReturn(Optional.of(user));

        assertNull(service.getProfile("a@b.pl").phoneNumber());
    }

    @Test
    void updateStoresPhoneInE164() {
        UserEntity user = UserEntity.builder().email("a@b.pl").build();
        when(repository.findByEmail("a@b.pl")).thenReturn(Optional.of(user));
        when(repository.save(any(UserEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        UserProfileResponse profile = service.updateProfile("a@b.pl", new UpdateProfileRequest(null, " 600 100 200 "));

        assertEquals("+48600100200", profile.phoneNumber());
    }

    @Test
    void unknownUserIsRejected() {
        when(repository.findByEmail("x@y.pl")).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> service.getProfile("x@y.pl"));
    }
}
