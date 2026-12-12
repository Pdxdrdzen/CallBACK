-- P0-7: ustawienie „słowa kluczowe od nieznanych numerów” (READAI §7.2, scenariusze S7/S8).
-- Domyślnie wyłączone, także dla istniejących kont: spam ze słowem alarmowym nie podnosi priorytetu.
ALTER TABLE users ADD COLUMN keywords_from_unknown_numbers BOOLEAN NOT NULL DEFAULT FALSE;