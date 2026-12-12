-- P1-8: refresh tokeny z rotacją. Krótki access token (15 min) + długi refresh token (30 dni).
-- W bazie tylko skrót SHA-256 tokenu: wyciek bazy nie daje gotowych tokenów.
CREATE TABLE refresh_tokens (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id        UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash     VARCHAR(64) NOT NULL UNIQUE,
    -- Wszystkie tokeny z jednego logowania mają tę samą rodzinę; ponowne użycie zużytego tokenu
    -- unieważnia całą rodzinę (ktoś ukradł token).
    family_id      UUID        NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL,
    expires_at     TIMESTAMPTZ NOT NULL,
    revoked_at     TIMESTAMPTZ,
    replaced_by_id UUID REFERENCES refresh_tokens (id) ON DELETE SET NULL
);

CREATE INDEX idx_refresh_tokens_family ON refresh_tokens (family_id);
CREATE INDEX idx_refresh_tokens_expires ON refresh_tokens (expires_at);
