package com.callback.backend.domain.model;

/**
 * Rola kontaktu (READAI §7.2). Rola mówi, jaki poziom priorytetu dostaje zwykła wiadomość
 * od tej osoby; słowo kluczowe może go podnieść. Punkty za rolę są w konfiguracji
 * ({@code callback.priority.role-points}), nie w enumie, żeby dało się je zmienić bez kodu.
 *
 * <p>NONE ma na razie znaczenie tymczasowe (READAI §13.1): 0 punktów, ale słowa kluczowe działają.
 */
public enum PriorityRole {
    NONE,
    LOW,
    MEDIUM,
    HIGH,
    CRITICAL
}
