-- P1-2: przypomnienia o niepotwierdzonych zdarzeniach CRITICAL/HIGH (READAI §8).

-- Tabela z V1 nigdy nie była używana (brak encji i kodu). Zakładała przypomnienie na każde zdarzenie,
-- a READAI §8.4 wymaga jednego przypomnienia na osobę, więc zastępuje ją tabela reminders.
DROP TABLE IF EXISTS interaction_sla_records;

CREATE TABLE reminders (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id            UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    -- Klucz osoby: numer kontaktu w E.164, a dla nieznanego nadawcy jego numer (E.164, jeśli się da).
    person_key         VARCHAR(100) NOT NULL,
    -- Usunięcie kontaktu nie zamyka przypomnienia; zostaje z samym numerem (READAI §9).
    contact_id         UUID         REFERENCES contacts (id) ON DELETE SET NULL,
    level              VARCHAR(20)  NOT NULL CHECK (level IN ('CRITICAL', 'HIGH')),
    status             VARCHAR(20)  NOT NULL CHECK (status IN ('OPEN', 'ACKNOWLEDGED', 'CALLED_BACK', 'AUTO_CLOSED', 'EXPIRED')),
    message_count      INTEGER      NOT NULL DEFAULT 0,
    missed_call_count  INTEGER      NOT NULL DEFAULT 0,
    first_event_at     TIMESTAMPTZ  NOT NULL,
    last_event_at      TIMESTAMPTZ  NOT NULL,
    next_reminder_at   TIMESTAMPTZ  NOT NULL,
    reminders_sent     INTEGER      NOT NULL DEFAULT 0,
    last_reminded_at   TIMESTAMPTZ,
    closed_at          TIMESTAMPTZ,
    close_reason       VARCHAR(30),
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    -- Blokada optymistyczna: monitor i odpowiedź użytkownika mogą zmienić ten sam wiersz w tej samej chwili.
    version            BIGINT       NOT NULL DEFAULT 0
);

-- Najwyżej jedno otwarte przypomnienie na osobę (READAI §8.4).
CREATE UNIQUE INDEX uq_reminders_open_person ON reminders (user_id, person_key) WHERE status = 'OPEN';
-- Monitor szuka otwartych przypomnień, którym minął termin.
CREATE INDEX idx_reminders_due ON reminders (next_reminder_at) WHERE status = 'OPEN';
CREATE INDEX idx_reminders_user_status ON reminders (user_id, status);

-- Historia odpowiedzi; „Nie” jest tylko zapisywane (READAI §8.3).
CREATE TABLE reminder_responses (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reminder_id  UUID        NOT NULL REFERENCES reminders (id) ON DELETE CASCADE,
    response     VARCHAR(20) NOT NULL CHECK (response IN ('YES', 'NO', 'CALLED_BACK')),
    responded_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_reminder_responses_reminder ON reminder_responses (reminder_id);

-- Które zdarzenia składają się na przypomnienie („Babcia: 5 wiadomości i 1 nieodebrane połączenie”).
ALTER TABLE incoming_messages ADD COLUMN reminder_id UUID REFERENCES reminders (id) ON DELETE SET NULL;
CREATE INDEX idx_incoming_messages_reminder ON incoming_messages (reminder_id);