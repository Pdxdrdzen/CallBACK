package com.callback.backend.application.service;

import com.callback.backend.infrastructure.persistence.entity.ContactEntity;
import com.callback.backend.infrastructure.persistence.repository.ContactJpaRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ContactMatcherTest {

    private final ContactJpaRepository repository = mock(ContactJpaRepository.class);
    private final ContactMatcher matcher = new ContactMatcher(repository);
    private final UUID user = UUID.randomUUID();

    @Test
    void senderInAnyFormatFindsTheContact() {
        ContactEntity babcia = ContactEntity.builder().name("Babcia").phoneNumber("+48600100300").build();
        when(repository.findByUserIdAndPhoneNumber(user, "+48600100300")).thenReturn(Optional.of(babcia));

        assertEquals(Optional.of(babcia), matcher.findBySender(user, "600 100 300"));
        assertEquals(Optional.of(babcia), matcher.findBySender(user, "0048600100300"));
    }

    @Test
    void namedSenderIsUnknownWithoutAskingTheDatabase() {
        assertTrue(matcher.findBySender(user, "Orange").isEmpty());
        verify(repository, never()).findByUserIdAndPhoneNumber(any(), any());
    }
}