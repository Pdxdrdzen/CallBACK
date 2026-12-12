-- P1-14: SMS-y operatora o nieodebranym połączeniu („Numer … dzwonil do Ciebie … ale nie nagral wiadomosci”).
-- Przychodzą z numerem dzwoniącego jako nadawcą; bez łączenia jedno połączenie od babci dawało 3 zdarzenia CRITICAL.

-- SMS rozpoznany jako powiadomienie operatora (liczony jak nieodebrane połączenie, bez słów kluczowych).
ALTER TABLE incoming_messages ADD COLUMN missed_call_notice BOOLEAN NOT NULL DEFAULT FALSE;

-- Zdarzenie dołączone do wcześniejszego (to samo nieodebrane połączenie): bez priorytetu, pusha i przypomnienia.
ALTER TABLE incoming_messages ADD COLUMN merged_into_id UUID REFERENCES incoming_messages (id) ON DELETE SET NULL;

-- Szukanie kandydatów do połączenia: zdarzenia użytkownika z ostatnich minut.
CREATE INDEX idx_incoming_messages_recipient_occurred ON incoming_messages (recipient_user_id, occurred_at);