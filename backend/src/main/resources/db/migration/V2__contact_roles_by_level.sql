-- Flyway Database Migration: V2__contact_roles_by_level.sql
-- Role kontaktów według poziomu priorytetu (READAI §7.2):
-- FAMILY / MANAGEMENT / CLIENT / STANDARD  ->  NONE / LOW / MEDIUM / HIGH / CRITICAL.
--
-- Przeniesienie istniejących danych (najbliższy poziom wg starych punktów 45 / 40 / 25 / 10):
--   FAMILY     (45) -> HIGH
--   MANAGEMENT (40) -> MEDIUM
--   CLIENT     (25) -> MEDIUM
--   STANDARD   (10) -> LOW
--   inne wartości   -> NONE
-- Nikt nie dostaje automatycznie CRITICAL – tę rolę użytkownik nadaje świadomie.

UPDATE contacts
SET priority_role = CASE priority_role
    WHEN 'FAMILY' THEN 'HIGH'
    WHEN 'MANAGEMENT' THEN 'MEDIUM'
    WHEN 'CLIENT' THEN 'MEDIUM'
    WHEN 'STANDARD' THEN 'LOW'
    WHEN 'NONE' THEN 'NONE'
    WHEN 'LOW' THEN 'LOW'
    WHEN 'MEDIUM' THEN 'MEDIUM'
    WHEN 'HIGH' THEN 'HIGH'
    WHEN 'CRITICAL' THEN 'CRITICAL'
    ELSE 'NONE'
END;

ALTER TABLE contacts
    ADD CONSTRAINT chk_contacts_priority_role
    CHECK (priority_role IN ('NONE', 'LOW', 'MEDIUM', 'HIGH', 'CRITICAL'));
