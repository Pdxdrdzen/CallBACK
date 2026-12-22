# Dokumentacja API - CallBACK (Faza 1 i 2)

> **Uwaga (2026-11-30):** dokument częściowo rozjeżdża się z kodem. W kodzie słowa kluczowe mają endpointy `/keywords/create` i `/keywords/get`, pole nazywa się `keyword`, nie ma roli `VIP`, a limity imienia i telefonu są inne. Ujednolicenie to zadania P3-1 i P3-2 w [ROADMAP.md](../ROADMAP.md). Role i wagi zmienią się też zgodnie z [READAI.md](../READAI.md) §7.

Poniższa dokumentacja opisuje zaimplementowane dotychczas funkcjonalności backendu, wymagane formaty danych (payload) oraz przykładowe odpowiedzi serwera. Wszystkie zabezpieczone endpointy wymagają przekazania nagłówka autoryzacyjnego z tokenem JWT.

## 0. Autoryzacja i autentykacja (Faza 1)
Aby przetestować moduły biznesowe, musisz najpierw uzyskać token dostępu.

**Zalogowanie użytkownika**
* **URL:** `POST /api/v1/auth/login`
* **Wymagane:** Ważne dane logowania w ciele żądania (zależnie od implementacji Fazy 1, zazwyczaj `email` i `password`).
* **Akcja testowa:** Skopiuj wygenerowany token (bez cudzysłowów). W Postmanie w zakładce **Authorization** wybierz typ **Bearer Token** i wklej skopiowany ciąg w pole Token. Ten krok jest wymagany dla wszystkich poniższych żądań.

**Rejestracja (od 2026-12-22, P1-17: trzy żądania)**
1. `POST /api/v1/auth/phone/code` z `{"phoneNumber": "600 100 200"}` → SMS z 6-cyfrowym kodem i `{"phoneNumber": "+48600100200", "resendAfter": 60, "expiresIn": 600}`. Numer musi być komórkowy (inaczej 400 z `fields.phoneNumber`). Kolejny kod na ten sam numer po 60 s, najwyżej 5 na dobę (429 z `Retry-After`).
2. `POST /api/v1/auth/phone/verify` z `{"phoneNumber": "+48600100200", "code": "123456"}` → `{"verificationToken": "...", "expiresIn": 1800}`. Zły lub nieaktualny kod → 400 z `fields.code`; po 5 błędach kod przestaje działać.
3. `POST /api/v1/auth/register` z `{"firstName": "Jan", "email": "jan@example.com", "password": "...", "verificationToken": "..."}` (`firstName` opcjonalne, do 50 znaków) → para tokenów jak przy logowaniu (niżej). Numer konta pochodzi z potwierdzenia, nie z treści żądania. Token jest jednorazowy, ale nieudana rejestracja (np. zajęty e-mail) go nie zużywa; nieważny → 400 z `fields.verificationToken`.

* **Hasło:** co najmniej 8 znaków, mała i wielka litera, cyfra i znak specjalny; najwyżej 72 bajty (limit BCrypt). Inaczej 400 z `fields.password`. Logowanie na starsze konta działa bez zmian.
* **Wysyłka SMS-ów:** `callback.sms.provider=log` (domyślnie) nic nie wysyła, tylko wypisuje kod w logu serwera – wyłącznie do pracy lokalnej. Prawdziwy dostawca to nowa klasa implementująca `SmsGateway`.

**E-mail (od 2026-12-12, P2-4):** przy rejestracji i logowaniu adres jest zapisywany i porównywany małymi literami bez spacji na brzegach – „Jan@Example.PL” i „jan@example.pl” to to samo konto (drugie konto → 409).

**Tokeny (od 2026-12-12, P1-8).** Rejestracja, logowanie i odświeżenie zwracają:
`{"accessToken": "eyJ...", "refreshToken": "q3Xv...", "tokenType": "Bearer", "expiresIn": 900, "refreshExpiresIn": 2592000}`
* `accessToken` – JWT do nagłówka `Authorization: Bearer …`, ważny 15 min (`expiresIn` w sekundach). Od P2-3 `sub` = id użytkownika, e-mail w claimie `email`; token usuniętego konta i token w starym formacie (sprzed P2-3) → `401`.
* `refreshToken` – ważny 30 dni, **jednorazowy**: służy tylko do odświeżenia i nie działa jako access token.
* **Odświeżenie:** `POST /api/v1/auth/refresh` z `{"refreshToken": "..."}` → nowa para; stary refresh token przestaje działać. Aplikacja powinna zapisać nowy refresh token przed kolejnym użyciem.
* **Ponowne użycie zużytego refresh tokenu** (np. skopiowanego) unieważnia wszystkie tokeny z tego logowania → `401`, trzeba się zalogować ponownie. Inne urządzenia (osobne logowania) działają dalej.
* **Wylogowanie:** `POST /api/v1/auth/logout` z `{"refreshToken": "..."}` → `204`; działa też dla nieznanego tokenu. Access token wygasa sam po najwyżej 15 min.
* **Błędy:** nieznany, wygasły lub zużyty refresh token → `401` `{"message": "Sesja wygasła. Zaloguj się ponownie."}`; brak pola → `400` z `fields.refreshToken`.

**Profil zalogowanego użytkownika**
* `GET /api/v1/users/me` → `{"email": "jan@example.com", "firstName": "Jan", "phoneNumber": "+48600100200", "keywordsFromUnknownNumbers": false}` (`phoneNumber` = `null` dla kont sprzed V4; numer w formacie E.164)
* `PUT /api/v1/users/me` z `{"firstName": "Jan", "phoneNumber": "600100200"}` → zmieniony profil; pominięte `firstName` zostaje bez zmian, puste usuwa imię; zły format = 400 z polem `fields.phoneNumber`.
* `PUT /api/v1/users/me/settings` z `{"keywordsFromUnknownNumbers": true}` → zmieniony profil. Ustawienie decyduje, czy słowa kluczowe działają dla numerów spoza kontaktów (READAI §7.2, scenariusze S7/S8); domyślnie `false`. Brak wartości = 400 z polem `fields.keywordsFromUnknownNumbers`. Dla kontaktu z rolą NONE słowa działają zawsze.

**Numery telefonów (od 2026-12-09, P0-5):** w kontaktach, rejestracji i profilu numer można podać w dowolnym typowym zapisie („600 100 200”, „+48 600-100-200”, „0048600100200”). Serwer zapisuje go i zwraca w formacie E.164 (`+48600100200`); numer bez prefiksu kraju jest traktowany jako polski. Nierozpoznany numer daje 400, a numer, który użytkownik ma już w kontaktach – 409; oba z `{"message": ..., "fields": {"phoneNumber": ...}}`.

**Nagłówki bezpieczeństwa (od 2026-12-12, P2-5):** każda odpowiedź ma `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`, `Content-Security-Policy: default-src 'none'; frame-ancestors 'none'` i `Cache-Control: no-store`; po HTTPS dodatkowo `Strict-Transport-Security: max-age=31536000 ; includeSubDomains`. Adres `/error` nie jest publiczny (401 bez tokenu).

**Kody błędów (od 2026-12-12, P1-7).** Każdy błąd ma treść `{"message": "...", "fields": {...}}`; `fields` wskazuje pole formularza, gdy błąd go dotyczy.

| Kod | Kiedy |
|---|---|
| 400 | niepoprawne dane: walidacja, zły format numeru, słowo bez liter i cyfr, nieczytelny JSON |
| 401 | logowanie: zły e-mail lub hasło (ten sam komunikat w obu przypadkach); brak, wygasły lub nieważny access token (od P1-8 – wcześniej 403; nagłówek `WWW-Authenticate: Bearer`) → odśwież token; nieważny refresh token → zaloguj ponownie |
| 403 | zarezerwowane: zalogowany, ale bez dostępu (obecnie nieużywane) |
| 404 | brak rekordu albo rekord innego użytkownika (ten sam komunikat – API nie zdradza, że cudzy rekord istnieje); nieistniejący adres |
| 405 | metoda HTTP nieobsługiwana pod adresem (nagłówek `Allow`) |
| 409 | duplikat: e-mail przy rejestracji (`fields.email`), numer w kontaktach (`fields.phoneNumber`), słowo kluczowe (`fields.keyword`) |
| 415 | treść inna niż JSON |
| 429 | za dużo prób (od P2-1): logowanie 10/min, rejestracja 10/h, wysłanie kodu SMS 10/h, sprawdzenie kodu 30/h, odświeżenie 30/min – na adres IP; zdarzenia z telefonu 120/min – na użytkownika. Nagłówek `Retry-After` (sekundy); udane żądania mają `X-RateLimit-Remaining` |
| 500 | tylko nieprzewidziana awaria serwera |

## 1. Moduł Zarządzania Kontaktami (Faza 2.1)

### Dodawanie nowego kontaktu
* **URL:** `POST /api/v1/contacts`
* **Zasady walidacji:** Imię (max 150 znaków), telefon (wymagany, format z plusem lub bez, cyfry, spacje, myślniki, max 30 znaków), email (opcjonalny, musi być poprawny), rola (NONE, LOW, MEDIUM, HIGH, CRITICAL – od migracji V2, patrz READAI §7.2).
* **Przykładowy Request (Body -> raw -> JSON):**
```json
{
  "name": "Jan Kowalski",
  "phoneNumber": "+48 123 456 789",
  "email": "jan.kowalski@example.com",
  "priorityRole": "CRITICAL"
}
```
* **Oczekiwany Response (201 Created):**
```json
{
  "id": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
  "name": "Jan Kowalski",
  "phoneNumber": "+48 123 456 789",
  "email": "jan.kowalski@example.com",
  "priorityRole": "CRITICAL"
}
```

### Pobieranie listy kontaktów (Paginacja)
* **URL:** `GET /api/v1/contacts?page=0&size=10`
* **Opis:** Pobiera kontakty zalogowanego użytkownika w formie stronicowanej. Parametry `page` (od 0) i `size` (ilość na stronę) są opcjonalne.
* **Oczekiwany Response (200 OK):**
```json
{
  "content": [
    {
      "id": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
      "name": "Jan Kowalski",
      "phoneNumber": "+48 123 456 789",
      "email": "jan.kowalski@example.com",
      "priorityRole": "CRITICAL"
    }
  ],
  "pageable": {
    "pageNumber": 0,
    "pageSize": 10,
    "sort": {
      "empty": true,
      "sorted": false,
      "unsorted": true
    },
    "offset": 0,
    "unpaged": false,
    "paged": true
  },
  "last": true,
  "totalPages": 1,
  "totalElements": 1,
  "size": 10,
  "number": 0,
  "first": true,
  "numberOfElements": 1,
  "empty": false
}
```

### Aktualizacja istniejącego kontaktu
* **URL:** `PUT /api/v1/contacts/{id}`
* **Opis:** Podmień `{id}` w URL na UUID z odpowiedzi tworzenia/pobierania kontaktu.
* **Przykładowy Request (Body -> raw -> JSON):**
```json
{
  "name": "Jan Kowalski (Zaktualizowany)",
  "phoneNumber": "+48 111 222 333",
  "email": "jan.nowy@example.com",
  "priorityRole": "MEDIUM"
}
```
* **Oczekiwany Response (200 OK):**
```json
{
  "id": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
  "name": "Jan Kowalski (Zaktualizowany)",
  "phoneNumber": "+48 111 222 333",
  "email": "jan.nowy@example.com",
  "priorityRole": "MEDIUM"
}
```

### Usuwanie kontaktu
* **URL:** `DELETE /api/v1/contacts/{id}`
* **Opis:** Trwale usuwa kontakt z bazy danych dla zalogowanego użytkownika.
* **Oczekiwany Response:** `204 No Content` (puste ciało odpowiedzi, co oznacza pomyślne wykonanie operacji bez zwracania danych).

## 2. Moduł Słów Kluczowych (Faza 2.2)

### Dodawanie słowa kluczowego
* **URL:** `POST /api/v1/keywords`
* **Zasady walidacji:** Słowo kluczowe jest wymagane, nie może być puste (max 50 znaków), system sam zapisuje je jako małe litery i ucina spacje. Waga musi być liczbą całkowitą z przedziału 1-5. Blokowane są duplikaty dla tego samego użytkownika.
* **Przykładowy Request (Body -> raw -> JSON):**
```json
{
  "word": "pilne",
  "weight": 5
}
```
* **Oczekiwany Response (201 Created):**
```json
{
  "id": "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d",
  "word": "pilne",
  "weight": 5
}
```

### Pobieranie listy słów kluczowych
* **URL:** `GET /api/v1/keywords`
* **Opis:** Zwraca pełną listę wszystkich słów kluczowych powiązanych z zalogowanym użytkownikiem (w tym przypadku bez paginacji, ponieważ zakłada się relatywnie krótką listę).
* **Oczekiwany Response (200 OK):**
```json
[
  {
    "id": "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d",
    "word": "pilne",
    "weight": 5
  },
  {
    "id": "c2a2b3d4-e5f6-47a8-9b1c-2d3e4f5a6b7c",
    "word": "wypadek",
    "weight": 4
  }
]
```

### Usuwanie słowa kluczowego
* **URL:** `DELETE /api/v1/keywords/{id}`
* **Opis:** Podmień `{id}` na UUID pobrane z endpointu GET. System weryfikuje własność rekordu (IDOR protection) przed wykonaniem zrzutu z bazy.
* **Oczekiwany Response:** `204 No Content` (puste ciało odpowiedzi).

## 3. Przyjmowanie zdarzeń z telefonu (potok)

### Wysłanie zdarzenia
* **URL:** `POST /api/v1/ingestion/events`
* **Autoryzacja:** wymagany nagłówek `Authorization: Bearer <token>`.
* **Odbiorca:** zawsze właściciel tokena (P0-3). Ciało żądania **nie** zawiera odbiorcy; pole `recipientUserId` wysłane przez starszego klienta jest ignorowane.
* **Body (JSON):**
```json
{
  "eventId": "5f471e60-f88b-4f6b-b344-45f78a4951ab",
  "type": "SMS",
  "sender": "600 100 300",
  "content": "Zadzwoń pilnie",
  "occurredAt": "2026-12-09T10:15:00+01:00"
}
```

| Pole | Wymagane | Opis |
|---|---|---|
| `eventId` | tak | UUID nadany na telefonie. Ponowna wysyłka z tym samym `eventId` nie tworzy duplikatu. |
| `type` | tak | `SMS`, `MISSED_CALL`, `ANSWERED_CALL` albo `OUTGOING_CALL`. |
| `sender` | nie | Numer w dowolnym zapisie (serwer dopasowuje kontakt w E.164). Pusty = numer zastrzeżony, traktowany jak nieznany. Maks. 100 znaków. |
| `content` | nie | Treść SMS-a; dłuższa niż 2000 znaków jest obcinana. Dla połączeń ignorowana. |
| `occurredAt` | tak | Czas zdarzenia na telefonie (ISO-8601 ze strefą). |

* **Oczekiwany Response (200 OK):**
```json
{
  "eventId": "5f471e60-f88b-4f6b-b344-45f78a4951ab",
  "status": "PROCESSED",
  "type": "SMS",
  "priority": "CRITICAL",
  "score": 80,
  "missedCallNotice": false,
  "mergedIntoEventId": null
}
```
* **`status`:** `PROCESSED` – nowe zdarzenie; `DUPLICATE` – to `eventId` było już przyjęte, odpowiedź zawiera wynik z pierwszego przyjęcia, a push nie jest wysyłany drugi raz. Telefon może więc bezpiecznie ponawiać wysyłkę. `MERGED` – to samo nieodebrane połączenie co wcześniejsze zdarzenie (patrz niżej): zdarzenie jest zapisane, ale bez pusha i przypomnienia; `priority`/`score` są tamtego zdarzenia, a `mergedIntoEventId` wskazuje jego `eventId`.
* **SMS operatora o nieodebranym połączeniu (od 2026-12-12, P1-14):** SMS typu „Numer 600100300 dzwonil do Ciebie… ale nie nagral wiadomosci” przychodzi z numerem dzwoniącego jako nadawcą. Serwer rozpoznaje go po zwrocie operatora **i** numerze nadawcy w treści (`missedCallNotice: true`) i liczy jak nieodebrane połączenie – bez słów kluczowych. Jeśli w oknie ±2 min (`callback.missed-call-merge.window`) jest już nieodebrane połączenie albo SMS operatora od tego samego numeru, nowe zdarzenie dostaje `MERGED`. Kolejność nie ma znaczenia. Dwa prawdziwe nieodebrane połączenia nie są łączone. Zwykły SMS („dzwoniłam do ciebie”) bez numeru nadawcy w treści nie jest rozpoznawany jako SMS operatora.
* **Typy:** `SMS` i `MISSED_CALL` dostają priorytet i push. `ANSWERED_CALL` i `OUTGOING_CALL` są tylko zapisywane (posłużą do zamykania przypomnień) – `priority` i `score` mają wartość `null`.
* **Błędy:** brak `eventId`, `type` lub `occurredAt` → `400` z `fields`; nieznany `type` → `400`; brak lub nieważny token → `401`.
## 4. Przypomnienia (P1-2, od 2026-12-12)

Zdarzenie CRITICAL albo HIGH otwiera przypomnienie dla osoby; kolejne zdarzenia CRITICAL/HIGH od tej samej osoby dołączają do niego (najwyżej jedno otwarte przypomnienie na osobę, READAI §8.4). Monitor wysyła push z przypomnieniem co 5 min (CRITICAL) albo co 30 min (HIGH); HIGH wygasa po 12 h. Wartości są w konfiguracji `callback.reminders.*`.

### Lista otwartych przypomnień
* **Endpoint:** `GET /api/v1/reminders`
* **Response (200):**
```json
[
  {
    "id": "fc7c513b-0244-4f6b-9894-90994120dae6",
    "status": "OPEN",
    "level": "CRITICAL",
    "contactName": "Babcia",
    "sender": "+48600100300",
    "messageCount": 1,
    "missedCallCount": 1,
    "firstEventAt": "2026-12-12T10:37:03.757Z",
    "lastEventAt": "2026-12-12T10:37:03.811Z",
    "remindersSent": 0,
    "nextReminderAt": "2026-12-12T10:42:03.827Z",
    "closedAt": null,
    "closeReason": null
  }
]
```
* `contactName` = `null`, gdy nadawca nie jest kontaktem (albo kontakt usunięto) – wtedy aplikacja pokazuje `sender`. Treści SMS-ów tu nie ma.
* Czas „babcia dzwoniła 35 minut temu” aplikacja liczy z `firstEventAt`.

### Odpowiedź na przypomnienie
* **Endpoint:** `POST /api/v1/reminders/{id}/answer`
* **Body:** `{"answer": "YES"}` – `YES` (zareagowałem) i `CALLED_BACK` (oddzwoniłem) zamykają przypomnienie; `NO` jest tylko zapisywane w historii, przypomnienia idą dalej (READAI §8.3).
* **Response (200):** przypomnienie po zmianie (`status`: `OPEN`, `ACKNOWLEDGED` albo `CALLED_BACK`; `nextReminderAt` = `null` po zamknięciu).
* Odpowiedź na już zamknięte przypomnienie (np. ze starego powiadomienia) zwraca 200 z jego stanem i niczego nie zmienia.
* **Błędy:** brak `answer` → 400 z `fields.answer`; nieznana wartość → 400; cudze lub nieistniejące przypomnienie → 404.

### Zamykanie automatyczne
Zdarzenie `ANSWERED_CALL` od osoby albo `OUTGOING_CALL` do niej (także nieodebrane przez nią) zamyka jej otwarte przypomnienie (`status` = `AUTO_CLOSED`, `closeReason` = typ połączenia). Połączenie sprzed pierwszego zdarzenia przypomnienia go nie zamyka.

### Push z przypomnieniem
Monitor zapisuje push do Outbox (`event_type` = `REMINDER_DUE`), dalej idzie tą samą drogą co zwykłe powiadomienie. Payload bez nadawcy i treści (READAI §10):
`{"kind": "REMINDER", "recipientUserId": "...", "priority": "CRITICAL", "reminderId": "...", "messageCount": 1, "missedCallCount": 1, "firstEventAt": "...", "reminderNumber": 1}` (format opisany w sekcji 5).

## 5. Push (P1-4, od 2026-12-12)

Każdy push (wiadomość w RabbitMQ i dane w FCM) ma ten sam format `PushPayload` – **bez nadawcy i treści SMS-a** (READAI §10). Aplikacja buduje tekst powiadomienia sama, po pobraniu szczegółów z API.

| Pole | `EVENT` (nowe zdarzenie) | `REMINDER` (przypomnienie) |
|---|---|---|
| `kind` | `EVENT` | `REMINDER` |
| `recipientUserId`, `priority` | tak | tak |
| `messageId`, `eventType` | tak (SMS operatora jako `MISSED_CALL`) | – |
| `reminderId`, `messageCount`, `missedCallCount`, `firstEventAt`, `reminderNumber` | – | tak |

Przykład `EVENT`: `{"kind": "EVENT", "recipientUserId": "...", "priority": "CRITICAL", "messageId": "...", "eventType": "SMS"}`

W FCM to wiadomość z samymi danymi (`data`, wszystkie wartości jako napisy), bez `notification`. CRITICAL i HIGH mają priorytet FCM „high” (budzi telefon), MEDIUM i LOW – „normal”. Dane zawierają też `channelId` – kanał Androida, na którym aplikacja pokazuje powiadomienie: `callback_critical`, `callback_high`, `callback_medium`, `callback_low` (od P1-5).

## 6. Urządzenia – tokeny FCM (P1-5, od 2026-12-12)

Aplikacja rejestruje token FCM po zalogowaniu i przy każdej jego zmianie (`onTokenRefresh`), a przy wylogowaniu go usuwa. Push idzie na wszystkie urządzenia użytkownika.

* **Rejestracja:** `POST /api/v1/users/me/devices` z `{"token": "<token FCM>"}` → `204 No Content`. Ponowna rejestracja tego samego tokena tylko go odświeża. Token zarejestrowany wcześniej przez inne konto (zmiana konta na tym samym telefonie) przechodzi na zalogowanego użytkownika.
* **Wyrejestrowanie:** `DELETE /api/v1/users/me/devices` z `{"token": "..."}` → `204`. Token jest w treści, a nie w adresie, żeby nie trafiał do logów serwera. Nieznany albo cudzy token niczego nie zmienia (też `204`).
* **Błędy:** pusty token → `400` z `fields.token`.
* **Po stronie serwera:** brak urządzeń → push pominięty (zdarzenie jest w historii); token odrzucony przez FCM jako nieaktualny → usuwany; chwilowy błąd FCM → wiadomość wraca do ponowienia.

## 7. Reguły powiadomień (P1-6, od 2026-12-12)

Jak powiadamiać o zdarzeniu danego poziomu (READAI §8.1). Wartości trafiają do danych każdego pusha (`sound`, `vibration`, `overrideDnd`), a aplikacja pokazuje powiadomienie zgodnie z nimi.

**Wartości domyślne:**

| Poziom | `sound` | `vibration` | `overrideDnd` |
|---|---|---|---|
| CRITICAL | `ALARM` | `LONG` | `true` |
| HIGH | `LOUD` | `SHORT` | `false` |
| MEDIUM | `DEFAULT` | `DEFAULT` | `false` |
| LOW | `SILENT` | `NONE` | `false` |

* **Lista:** `GET /api/v1/notification-rules` → 4 reguły od CRITICAL do LOW: `[{"level": "CRITICAL", "sound": "ALARM", "vibration": "LONG", "overrideDnd": true, "custom": false}, ...]`. `custom` = użytkownik zmienił wartości domyślne.
* **Zmiana:** `PUT /api/v1/notification-rules/{level}` z `{"sound": "LOUD", "vibration": "SHORT", "overrideDnd": false}` → reguła po zmianie. Wartości: `sound` ∈ `ALARM`, `LOUD`, `DEFAULT`, `SILENT`; `vibration` ∈ `LONG`, `SHORT`, `DEFAULT`, `NONE`.
* **Przywrócenie domyślnych:** `DELETE /api/v1/notification-rules/{level}` → reguła domyślna (`custom: false`).
* **Błędy:** brak pola → 400 z `fields`; nieznany poziom albo wartość → 400; `overrideDnd: true` dla MEDIUM lub LOW → 400 z `fields.overrideDnd` (omijanie „Nie przeszkadzać” tylko dla CRITICAL i HIGH).