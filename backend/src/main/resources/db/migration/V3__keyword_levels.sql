-- Flyway Database Migration: V3__keyword_levels.sql
-- Słowa kluczowe: waga 1–5 (mnożona razy 10 i sumowana) -> poziom z punktami 25 / 40 / 55 (READAI §7.2).
-- Kolumna weight przechowuje teraz punkty poziomu:
--   waga 1–2 -> 25 (MEDIUM)
--   waga 3–4 -> 40 (HIGH)
--   waga 5   -> 55 (HIGHEST)

UPDATE emergency_keywords
SET weight = CASE
    WHEN weight IN (25, 40, 55) THEN weight
    WHEN weight >= 5 THEN 55
    WHEN weight >= 3 THEN 40
    ELSE 25
END;

ALTER TABLE emergency_keywords
    ADD CONSTRAINT chk_emergency_keywords_level_points
    CHECK (weight IN (25, 40, 55));
