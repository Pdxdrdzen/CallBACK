-- P1-6: reguły powiadomień per poziom (READAI §8.1): dźwięk, wibracja, omijanie trybu „Nie przeszkadzać”.

-- Tabela z V1 nigdy nie była używana (brak encji i kodu) i miała model „od poziomu min_priority”.
-- READAI §8.1 opisuje ustawienia osobno dla każdego poziomu, więc tabela jest tworzona od nowa.
DROP TABLE IF EXISTS notification_rules;

-- Wiersz istnieje tylko dla poziomu, który użytkownik zmienił; pozostałe mają wartości domyślne z kodu.
CREATE TABLE notification_rules (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id      UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    level        VARCHAR(20) NOT NULL CHECK (level IN ('CRITICAL', 'HIGH', 'MEDIUM', 'LOW')),
    sound        VARCHAR(20) NOT NULL CHECK (sound IN ('ALARM', 'LOUD', 'DEFAULT', 'SILENT')),
    vibration    VARCHAR(20) NOT NULL CHECK (vibration IN ('LONG', 'SHORT', 'DEFAULT', 'NONE')),
    override_dnd BOOLEAN     NOT NULL DEFAULT FALSE,
    -- Omijanie „Nie przeszkadzać” tylko dla zdarzeń, które naprawdę tego wymagają.
    CONSTRAINT chk_notification_rules_dnd CHECK (override_dnd = FALSE OR level IN ('CRITICAL', 'HIGH')),
    CONSTRAINT uq_notification_rules_user_level UNIQUE (user_id, level)
);