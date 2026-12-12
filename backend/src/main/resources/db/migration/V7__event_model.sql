-- P0-6: model zdarzenia (READAI §6). Telefon zgłasza SMS-y i połączenia z własnym eventId.

ALTER TABLE incoming_messages ADD COLUMN event_id UUID;
ALTER TABLE incoming_messages ADD COLUMN event_type VARCHAR(30);
ALTER TABLE incoming_messages ADD COLUMN occurred_at TIMESTAMPTZ;
ALTER TABLE incoming_messages ADD COLUMN priority_score INTEGER;

-- Dotychczasowe wiersze to SMS-y bez eventId z telefonu: dostają nowy UUID i czas przyjęcia jako czas zdarzenia.
UPDATE incoming_messages
SET event_id    = gen_random_uuid(),
    event_type  = 'SMS',
    occurred_at = created_at;

ALTER TABLE incoming_messages ALTER COLUMN event_id SET NOT NULL;
ALTER TABLE incoming_messages ALTER COLUMN event_type SET NOT NULL;
ALTER TABLE incoming_messages ALTER COLUMN occurred_at SET NOT NULL;

ALTER TABLE incoming_messages ADD CONSTRAINT chk_incoming_messages_event_type
    CHECK (event_type IN ('SMS', 'MISSED_CALL', 'ANSWERED_CALL', 'OUTGOING_CALL'));

-- Deduplikacja: ten sam eventId od tego samego użytkownika zapisuje się tylko raz.
-- Zakres per użytkownik, bo eventId nadaje klient – jeden użytkownik nie może „zająć” identyfikatora innemu.
ALTER TABLE incoming_messages ADD CONSTRAINT uq_incoming_messages_user_event
    UNIQUE (recipient_user_id, event_id);

-- Połączenia nie mają treści, a odebrane i wychodzące nie dostają priorytetu.
ALTER TABLE incoming_messages ALTER COLUMN raw_content DROP NOT NULL;
ALTER TABLE incoming_messages ALTER COLUMN sanitized_content DROP NOT NULL;
ALTER TABLE incoming_messages ALTER COLUMN calculated_priority DROP NOT NULL;