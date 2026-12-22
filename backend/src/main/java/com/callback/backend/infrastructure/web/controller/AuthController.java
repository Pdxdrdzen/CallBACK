package com.callback.backend.infrastructure.web.controller;

import com.callback.backend.application.auth.PhoneVerificationService;
import com.callback.backend.application.dto.PhoneCodeRequest;
import com.callback.backend.application.dto.PhoneCodeResponse;
import com.callback.backend.application.dto.PhoneVerifiedResponse;
import com.callback.backend.application.dto.PhoneVerifyRequest;
import com.callback.backend.application.dto.AuthResponse;
import com.callback.backend.application.dto.LoginRequest;
import com.callback.backend.application.dto.RefreshTokenRequest;
import com.callback.backend.application.dto.RegisterRequest;
import com.callback.backend.application.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final PhoneVerificationService phoneVerificationService;

    /** Krok 1 rejestracji: kod SMS na podany numer (P1-17). */
    @PostMapping("/phone/code")
    public ResponseEntity<PhoneCodeResponse> sendPhoneCode(@Valid @RequestBody PhoneCodeRequest request) {
        return ResponseEntity.ok(phoneVerificationService.sendCode(request.phoneNumber()));
    }

    /** Krok 2: poprawny kod daje jednorazowe potwierdzenie numeru do {@code /register}. */
    @PostMapping("/phone/verify")
    public ResponseEntity<PhoneVerifiedResponse> verifyPhone(@Valid @RequestBody PhoneVerifyRequest request) {
        return ResponseEntity.ok(phoneVerificationService.verify(request.phoneNumber(), request.code()));
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        AuthResponse response = authService.register(request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        AuthResponse response = authService.login(request);
        return ResponseEntity.ok(response);
    }

    /** Nowa para tokenów za refresh token; stary przestaje działać (P1-8). */
    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return ResponseEntity.ok(authService.refresh(request.refreshToken()));
    }

    /** Wylogowanie urządzenia: refresh token i jego następcy przestają działać. */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@Valid @RequestBody RefreshTokenRequest request) {
        authService.logout(request.refreshToken());
        return ResponseEntity.noContent().build();
    }

}
