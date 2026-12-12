package com.callback.backend.application.service.impl;

import com.callback.backend.application.dto.CreateKeywordRequest;
import com.callback.backend.application.dto.KeywordResponse;
import com.callback.backend.application.service.KeywordService;
import com.callback.backend.common.exception.ConflictException;
import com.callback.backend.common.exception.InvalidFieldException;
import com.callback.backend.common.exception.NotFoundException;
import com.callback.backend.common.text.KeywordMatcher;
import com.callback.backend.domain.model.KeywordLevel;
import com.callback.backend.infrastructure.persistence.entity.KeywordEntity;
import com.callback.backend.infrastructure.persistence.entity.UserEntity;
import com.callback.backend.infrastructure.persistence.repository.KeywordJpaRepository;
import com.callback.backend.infrastructure.persistence.repository.UserJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class KeywordServiceImpl implements KeywordService {

    private final KeywordJpaRepository keywordRepository;
    private final UserJpaRepository userRepository;

    private static final String NO_USER="Nie znaleziono użytkownika";
    private static final Locale POLISH = Locale.forLanguageTag("pl");

    @Override
    @Transactional
    public KeywordResponse createKeyword(String userEmail, CreateKeywordRequest request) {
        UserEntity user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new NotFoundException(NO_USER));

        String normalizedWord = request.keyword().trim().toLowerCase(POLISH);
        List<String> words = KeywordMatcher.words(normalizedWord);

        if (words.isEmpty()) {
            throw new InvalidFieldException("keyword", "Słowo kluczowe musi zawierać litery lub cyfry.");
        }
        // „pomóż” i „pomoz” dopasowują się tak samo (READAI §7.3), więc to ten sam wpis.
        boolean duplicate = keywordRepository.findAllByUserId(user.getId()).stream()
                .anyMatch(existing -> KeywordMatcher.words(existing.getKeyword()).equals(words));
        if (duplicate) {
            throw new ConflictException("keyword", "To słowo kluczowe już istnieje.");
        }

        KeywordEntity keyword = KeywordEntity.builder()
                .user(user)
                .keyword(normalizedWord)
                .weight(request.level().points())
                .build();

        return mapToResponse(keywordRepository.save(keyword));
    }

    @Override
    @Transactional
    public void deleteKeyword(String userEmail, UUID keywordId) {
        UserEntity user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new NotFoundException(NO_USER));

        KeywordEntity keyword = keywordRepository.findByIdAndUserId(keywordId, user.getId())
                .orElseThrow(() -> new NotFoundException("Nie znaleziono słowa kluczowego"));

        keywordRepository.delete(keyword);
    }

    @Override
    public List<KeywordResponse> getKeywords(String userEmail) {
        UserEntity user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new NotFoundException(NO_USER));

        return keywordRepository.findAllByUserId(user.getId()).stream()
                .map(this::mapToResponse)
                .toList();
    }

    private KeywordResponse mapToResponse(KeywordEntity entity) {
        return new KeywordResponse(
                entity.getId(),
                entity.getKeyword(),
                KeywordLevel.fromPoints(entity.getWeight()),
                entity.getWeight());
    }
}