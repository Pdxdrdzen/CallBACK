-- P1-5: tokeny FCM urządzeń użytkownika. Bez nich push nigdy nie dotrze.

CREATE TABLE user_devices (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id      UUID          NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    -- Token nadaje FCM; jest unikalny dla instalacji aplikacji. Ten sam token po zmianie konta przechodzi
    -- na nowego użytkownika (zamiast wysyłać mu pushe poprzedniego).
    fcm_token    VARCHAR(4096) NOT NULL UNIQUE,
    created_at   TIMESTAMPTZ   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_seen_at TIMESTAMPTZ   NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_user_devices_user ON user_devices (user_id);