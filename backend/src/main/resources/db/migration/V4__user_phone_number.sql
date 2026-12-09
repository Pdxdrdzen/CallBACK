-- Flyway Database Migration: V4__user_phone_number.sql
-- Numer telefonu właściciela konta. Aplikacja operuje na numerze, więc to on identyfikuje
-- użytkownika w interfejsie. Kolumna dopuszcza NULL, bo konta sprzed tej migracji go nie mają;
-- nowe konta podają numer przy rejestracji, stare mogą go uzupełnić przez PUT /api/v1/users/me.

ALTER TABLE users
    ADD COLUMN phone_number VARCHAR(30);