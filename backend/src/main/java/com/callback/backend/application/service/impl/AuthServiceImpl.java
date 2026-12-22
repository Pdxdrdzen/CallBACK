package com.callback.backend.application.service.impl;

import com.callback.backend.application.auth.PhoneVerificationService;
import com.callback.backend.application.auth.RefreshTokenService;
import com.callback.backend.application.dto.AuthResponse;
import com.callback.backend.application.dto.LoginRequest;
import com.callback.backend.application.dto.RegisterRequest;
import com.callback.backend.application.service.AuthService;
import com.callback.backend.common.exception.ConflictException;
import com.callback.backend.common.exception.InvalidCredentialsException;
import com.callback.backend.common.security.PasswordPolicy;
import com.callback.backend.common.text.Emails;
import com.callback.backend.common.text.Names;
import com.callback.backend.infrastructure.persistence.entity.UserEntity;
import com.callback.backend.infrastructure.persistence.repository.UserJpaRepository;

import com.callback.backend.infrastructure.security.JwtService;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final UserJpaRepository userJpaRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final PhoneVerificationService phoneVerificationService;

    /** Hash losowego hasła tym samym koderem (ten sam koszt BCrypt), liczony raz przy starcie. */
    private String dummyPasswordHash;

    @PostConstruct
    void initDummyHash() {
        dummyPasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    @Override
    @Transactional
    public AuthResponse register(RegisterRequest request) {

        PasswordPolicy.requireHashable(request.password());
        String email = Emails.normalize(request.email());
        if (userJpaRepository.existsByEmail(email)) {
            throw new ConflictException("email", "Użytkownik o podanym adresie email już istnieje.");
        }


        UserEntity user = UserEntity.builder()
                .email(email)
                .firstName(Names.normalize(request.firstName()))
                .passwordHash(passwordEncoder.encode(request.password()))
                .phoneNumber(phoneVerificationService.consume(request.verificationToken()))
                .role("STANDARD")
                .build();


        userJpaRepository.save(user);


        return tokensFor(user, refreshTokenService.issue(user));
    }

    @Override
    @Transactional
    public AuthResponse login(LoginRequest request) {

        UserEntity user = userJpaRepository.findByEmail(Emails.normalize(request.email())).orElse(null);

        // P2-2: hasło jest sprawdzane BCryptem zawsze, także dla nieistniejącego konta (z hashem-atrapą).
        // Inaczej odpowiedź dla nieznanego e-maila przychodzi ok. 0,25 s szybciej i po czasie odpowiedzi
        // można ustalić, które adresy mają konto.
        String hash = user != null ? user.getPasswordHash() : dummyPasswordHash;
        boolean passwordMatches = passwordEncoder.matches(request.password(), hash);
        if (user == null || !passwordMatches) {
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
