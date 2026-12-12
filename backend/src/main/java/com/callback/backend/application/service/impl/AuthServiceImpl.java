package com.callback.backend.application.service.impl;

import com.callback.backend.application.auth.RefreshTokenService;
import com.callback.backend.application.dto.AuthResponse;
import com.callback.backend.application.dto.LoginRequest;
import com.callback.backend.application.dto.RegisterRequest;
import com.callback.backend.application.service.AuthService;
import com.callback.backend.common.exception.ConflictException;
import com.callback.backend.common.exception.InvalidCredentialsException;
import com.callback.backend.common.phone.PhoneNumbers;
import com.callback.backend.infrastructure.persistence.entity.UserEntity;
import com.callback.backend.infrastructure.persistence.repository.UserJpaRepository;

import com.callback.backend.infrastructure.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final UserJpaRepository userJpaRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;

    @Override
    @Transactional
    public AuthResponse register(RegisterRequest request) {

        if (userJpaRepository.existsByEmail(request.email())) {
            throw new ConflictException("email", "Użytkownik o podanym adresie email już istnieje.");
        }


        UserEntity user = UserEntity.builder()
                .email(request.email())
                .passwordHash(passwordEncoder.encode(request.password()))
                .phoneNumber(PhoneNumbers.requireE164(request.phoneNumber()))
                .role("STANDARD")
                .build();


        userJpaRepository.save(user);


        return tokensFor(user, refreshTokenService.issue(user));
    }

    @Override
    @Transactional
    public AuthResponse login(LoginRequest request) {

        UserEntity user = userJpaRepository.findByEmail(request.email())
                .orElseThrow(InvalidCredentialsException::new);


        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }


        return tokensFor(user, refreshTokenService.issue(user));
    }

    // Bez @Transactional: rotate() ma własną transakcję z noRollbackFor; zewnętrzna transakcja
    // wycofałaby unieważnienie rodziny po wykryciu ponownego użycia tokenu.
    @Override
    public AuthResponse refresh(String refreshToken) {
        RefreshTokenService.Issued issued = refreshTokenService.rotate(refreshToken);
        return tokensFor(issued.user(), issued.token());
    }

    @Override
    public void logout(String refreshToken) {
        refreshTokenService.revoke(refreshToken);
    }

    private AuthResponse tokensFor(UserEntity user, String refreshToken) {
        return new AuthResponse(jwtService.generateToken(user), refreshToken, "Bearer",
                jwtService.expirationSeconds(), refreshTokenService.ttlSeconds());
    }
}
