-- P1-17: potwierdzenie numeru telefonu kodem SMS przed rejestracją. Jeden wiersz na numer.
-- Kod i token tylko jako skróty (BCrypt i SHA-256).
CREATE TABLE phone_verifications (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    phone_number     VARCHAR(30) NOT NULL UNIQUE,
    code_hash        VARCHAR(100),
    code_expires_at  TIMESTAMPTZ,
    attempts         INTEGER     NOT NULL DEFAULT 0,
    last_sent_at     TIMESTAMPTZ NOT NULL,
    window_start     TIMESTAMPTZ NOT NULL,
    sent_in_window   INTEGER     NOT NULL DEFAULT 0,
    token_hash       VARCHAR(64) UNIQUE,
    token_expires_at TIMESTAMPTZ
);

CREATE INDEX idx_phone_verifications_last_sent ON phone_verifications (last_sent_at);
