-- Flyway Database Migration: V6__contacts_unique_phone.sql
-- P0-5: jeden numer = jeden kontakt danego użytkownika. Numery są już w E.164 i bez
-- duplikatów (V5). Ograniczenie UNIQUE tworzy własny indeks, więc stary zwykły indeks
-- na (user_id, phone_number) z V1 jest zbędny.

DROP INDEX IF EXISTS idx_contacts_user_phone;

ALTER TABLE contacts
    ADD CONSTRAINT uq_contacts_user_phone UNIQUE (user_id, phone_number);