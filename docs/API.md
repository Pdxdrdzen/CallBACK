# Dokumentacja API - CallBACK (Faza 1 i 2)

> **Uwaga (2026-11-30):** dokument częściowo rozjeżdża się z kodem. W kodzie słowa kluczowe mają endpointy `/keywords/create` i `/keywords/get`, pole nazywa się `keyword`, nie ma roli `VIP`, a limity imienia i telefonu są inne. Ujednolicenie to zadania P3-1 i P3-2 w [ROADMAP.md](../ROADMAP.md). Role i wagi zmienią się też zgodnie z [READAI.md](../READAI.md) §7.

Poniższa dokumentacja opisuje zaimplementowane dotychczas funkcjonalności backendu, wymagane formaty danych (payload) oraz przykładowe odpowiedzi serwera. Wszystkie zabezpieczone endpointy wymagają przekazania nagłówka autoryzacyjnego z tokenem JWT.

## 0. Autoryzacja i autentykacja (Faza 1)
Aby przetestować moduły biznesowe, musisz najpierw uzyskać token dostępu.

**Zalogowanie użytkownika**
* **URL:** `POST /api/v1/auth/login`
* **Wymagane:** Ważne dane logowania w ciele żądania (zależnie od implementacji Fazy 1, zazwyczaj `email` i `password`).
* **Akcja testowa:** Skopiuj wygenerowany token (bez cudzysłowów). W Postmanie w zakładce **Authorization** wybierz typ **Bearer Token** i wklej skopiowany ciąg w pole Token. Ten krok jest wymagany dla wszystkich poniższych żądań.

**Rejestracja**
* **URL:** `POST /api/v1/auth/register`
* **Body:** `{"email": "jan@example.com", "password": "min8znakow", "phoneNumber": "+48 600 100 200"}` – numer wymagany od migracji V4, walidacja jak w kontaktach.
* **Response (200):** `{"accessToken": "..."}`

**Profil zalogowanego użytkownika**
* `GET /api/v1/users/me` → `{"email": "jan@example.com", "phoneNumber": "+48600100200", "keywordsFromUnknownNumbers": false}` (`phoneNumber` = `null` dla kont sprzed V4; numer w formacie E.164)
* `PUT /api/v1/users/me` z `{"phoneNumber": "600100200"}` → zmieniony profil; zły format = 400 z polem `fields.phoneNumber`.
* `PUT /api/v1/users/me/settings` z `{"keywordsFromUnknownNumbers": true}` → zmieniony profil. Ustawienie decyduje, czy słowa kluczowe działają dla numerów spoza kontaktów (READAI §7.2, scenariusze S7/S8); domyślnie `false`. Brak wartości = 400 z polem `fields.keywordsFromUnknownNumbers`. Dla kontaktu z rolą NONE słowa działają zawsze.

**Numery telefonów (od 2026-12-09, P0-5):** w kontaktach, rejestracji i profilu numer można podać w dowolnym typowym zapisie („600 100 200”, „+48 600-100-200”, „0048600100200”). Serwer zapisuje go i zwraca w formacie E.164 (`+48600100200`); numer bez prefiksu kraju jest traktowany jako polski. Nierozpoznany numer daje 400, a numer, który użytkownik ma już w kontaktach – 409; oba z `{"message": ..., "fields": {"phoneNumber": ...}}`.

**Kody błędów (od 2026-12-12, P1-7).** Każdy błąd ma treść `{"message": "...", "fields": {...}}`; `fields` wskazuje pole formularza, gdy błąd go dotyczy.

| Kod | Kiedy |
|---|---|
| 400 | niepoprawne dane: walidacja, zły format numeru, słowo bez liter i cyfr, nieczytelny JSON |
| 401 | logowanie: zły e-mail lub hasło (ten sam komunikat w obu przypadkach) |
| 403 | brak lub nieważny token |
| 404 | brak rekordu albo rekord innego użytkownika (ten sam komunikat – API nie zdradza, że cudzy rekord istnieje); nieistniejący adres |
| 405 | metoda HTTP nieobsługiwana pod adresem (nagłówek `Allow`) |
| 409 | duplikat: e-mail przy rejestracji (`fields.email`), numer w kontaktach (`fields.phoneNumber`), słowo kluczowe (`fields.keyword`) |
| 415 | treść inna niż JSON |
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
  "score": 80
}
```
* **`status`:** `PROCESSED` – nowe zdarzenie; `DUPLICATE` – to `eventId` było już przyjęte, odpowiedź zawiera wynik z pierwszego przyjęcia, a push nie jest wysyłany drugi raz. Telefon może więc bezpiecznie ponawiać wysyłkę.
* **Typy:** `SMS` i `MISSED_CALL` dostają priorytet i push. `ANSWERED_CALL` i `OUTGOING_CALL` są tylko zapisywane (posłużą do zamykania przypomnień) – `priority` i `score` mają wartość `null`.
* **Błędy:** brak `eventId`, `type` lub `occurredAt` → `400` z `fields`; nieznany `type` → `400`; brak lub nieważny token → `403`.