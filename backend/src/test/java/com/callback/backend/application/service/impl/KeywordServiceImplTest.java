package com.callback.backend.application.service.impl;

import com.callback.backend.application.dto.CreateKeywordRequest;
import com.callback.backend.common.exception.ConflictException;
import com.callback.backend.common.exception.InvalidFieldException;
import com.callback.backend.domain.model.KeywordLevel;
import com.callback.backend.infrastructure.persistence.entity.KeywordEntity;
import com.callback.backend.infrastructure.persistence.entity.UserEntity;
import com.callback.backend.infrastructure.persistence.repository.KeywordJpaRepository;
import com.callback.backend.infrastructure.persistence.repository.UserJpaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KeywordServiceImplTest {

    @Mock
    private KeywordJpaRepository keywordRepository;
    @Mock
    private UserJpaRepository userRepository;
    @InjectMocks
    private KeywordServiceImpl service;

    private final UserEntity user = UserEntity.builder().id(UUID.randomUUID()).email("a@b.pl").build();

    @BeforeEach
    void setUp() {
        when(userRepository.findByEmail("a@b.pl")).thenReturn(Optional.of(user));
    }

    @Test
    void sameWordWithoutPolishCharactersIsADuplicate() {
        when(keywordRepository.findAllByUserId(user.getId()))
                .thenReturn(List.of(KeywordEntity.builder().keyword("pomóż").weight(55).build()));

        ConflictException e = assertThrows(ConflictException.class,
                () -> service.createKeyword("a@b.pl", new CreateKeywordRequest("POMOZ", KeywordLevel.HIGH)));

        assertEquals("keyword", e.getField());
        verify(keywordRepository, never()).save(any());
    }

    @Test
    void keywordWithoutLettersOrDigitsIsRejected() {
        InvalidFieldException e = assertThrows(InvalidFieldException.class,
                () -> service.createKeyword("a@b.pl", new CreateKeywordRequest("!!! 🚑", KeywordLevel.HIGH)));

        assertEquals("keyword", e.getField());
        verify(keywordRepository, never()).save(any());
    }

    @Test
    void newKeywordKeepsPolishCharactersForDisplay() {
        when(keywordRepository.findAllByUserId(user.getId())).thenReturn(List.of());
        when(keywordRepository.save(any(KeywordEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        assertEquals("pomóż", service.createKeyword("a@b.pl", new CreateKeywordRequest(" Pomóż ", KeywordLevel.HIGH)).keyword());
    }
}