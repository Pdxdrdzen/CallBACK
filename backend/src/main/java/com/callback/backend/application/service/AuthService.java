package com.callback.backend.application.service;

import com.callback.backend.application.dto.AuthResponse;
import com.callback.backend.application.dto.LoginRequest;
import com.callback.backend.application.dto.RegisterRequest;

public interface AuthService {
    AuthResponse register(RegisterRequest request);
    AuthResponse login(LoginRequest request);

    /** Zużywa refresh token i wydaje nową parę tokenów (P1-8). */
    AuthResponse refresh(String refreshToken);

    /** Unieważnia refresh token i jego rodzinę (wylogowanie tego urządzenia). */
    void logout(String refreshToken);
}
