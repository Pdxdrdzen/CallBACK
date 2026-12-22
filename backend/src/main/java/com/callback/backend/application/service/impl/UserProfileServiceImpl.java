package com.callback.backend.application.service.impl;

import com.callback.backend.application.dto.UpdateProfileRequest;
import com.callback.backend.application.dto.UpdateSettingsRequest;
import com.callback.backend.application.dto.UserProfileResponse;
import com.callback.backend.application.service.UserProfileService;
import com.callback.backend.common.exception.NotFoundException;
import com.callback.backend.common.phone.PhoneNumbers;
import com.callback.backend.common.text.Names;
import com.callback.backend.infrastructure.persistence.entity.UserEntity;
import com.callback.backend.infrastructure.persistence.repository.UserJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Odczyt i zmiana profilu zalogowanego użytkownika (imię, numer telefonu, ustawienia).
 */
@Service
@RequiredArgsConstructor
public class UserProfileServiceImpl implements UserProfileService {

    private final UserJpaRepository userJpaRepository;

    @Override
    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(String userEmail) {
        return toResponse(findUser(userEmail));
    }

    @Override
    @Transactional
    public UserProfileResponse updateProfile(String userEmail, UpdateProfileRequest request) {
        UserEntity user = findUser(userEmail);
        if (request.firstName() != null) {
            user.setFirstName(Names.normalize(request.firstName()));
        }
        user.setPhoneNumber(PhoneNumbers.requireE164(request.phoneNumber()));
        return toResponse(userJpaRepository.save(user));
    }

    @Override
    @Transactional
    public UserProfileResponse updateSettings(String userEmail, UpdateSettingsRequest request) {
        UserEntity user = findUser(userEmail);
        user.setKeywordsFromUnknownNumbers(request.keywordsFromUnknownNumbers());
        return toResponse(userJpaRepository.save(user));
    }

    private UserEntity findUser(String userEmail) {
        return userJpaRepository.findByEmail(userEmail)
                .orElseThrow(() -> new NotFoundException("Nie znaleziono użytkownika."));
    }

    private static UserProfileResponse toResponse(UserEntity user) {
        return new UserProfileResponse(user.getEmail(), user.getFirstName(), user.getPhoneNumber(), user.isKeywordsFromUnknownNumbers());
    }
}