-- P3-3: słowa alarmowe to zwykły tekst dopasowywany od początku wyrazu (READAI §7.3), bez wyrażeń regularnych.
-- Kolumny is_regex i is_active z V1 nigdy nie były używane przez kod.
DROP INDEX IF EXISTS idx_keywords_user_active;
ALTER TABLE emergency_keywords DROP COLUMN is_regex;
ALTER TABLE emergency_keywords DROP COLUMN is_active;

CREATE INDEX idx_keywords_user ON emergency_keywords (user_id);
