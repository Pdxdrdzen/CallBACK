# CallBACK – Roadmapa

Żywy dokument stanu projektu. Claude aktualizuje go po każdej zmianie: przenosi wykonane zadania do sekcji 1 i dopisuje wpis do dziennika zmian (sekcja 5). Problemy, decyzje i ważny kod trafiają dodatkowo do [docs/NOTATKI-IMPLEMENTACYJNE.md](docs/NOTATKI-IMPLEMENTACYJNE.md). Założenia systemu opisuje [READAI.md](READAI.md). Jeśli zadanie jest z nim sprzeczne, wygrywa READAI.md.

**Stan na:** 2026-12-09
**Zasada pracy:** jedno zadanie = jeden branch od `main` (np. `callBACK-p0-4-sekret-jwt`), potem commit, push i PR.

Priorytety:
- **P0** – blokuje sens systemu albo jest luką bezpieczeństwa; robić najpierw.
- **P1** – rdzeń tematu pracy; bez tego praca jest niekompletna.
- **P2** – wymagane przez temat lub dobre praktyki, ale system działa bez tego.
- **P3** – porządki, dokumentacja, rzeczy opcjonalne.

---

## 1. Zrobione i działa (nie wymaga zmian)

Stan zweryfikowany przeglądem kodu z 29.11.2026. Backend nie ma jeszcze testów automatycznych, więc „działa” oznacza „poprawne w przeglądzie”, a nie „przetestowane”.

| Obszar | Co jest | Gdzie |
|---|---|---|
| Środowisko | Docker Compose: PostgreSQL 15 i RabbitMQ z panelem, własna sieć, healthchecki, limity pamięci, wolumeny | `docker-compose.yml` |
| Baza | Flyway V1–V6 uruchamiany przy starcie aplikacji (`spring-boot-starter-flyway`), Hibernate w trybie `validate`; V1–V6 sprawdzone na PostgreSQL 15 (2026-12-09) | `backend/src/main/resources/db/migration/`, `backend/src/main/java/db/migration/` |
| Numery telefonów (P0-5) | E.164 (libphonenumber, domyślnie PL) przy zapisie kontaktu, rejestracji i zmianie profilu; `ContactMatcher` szuka nadawcy po tym samym formacie; duplikat numeru = 400 z `fields.phoneNumber`; migracja V5 (Java) normalizuje stare dane i scala duplikaty, V6 dodaje `UNIQUE (user_id, phone_number)`; 23 testy | `common/phone/PhoneNumbers.java`, `ContactMatcher`, `V5__normalize_phone_numbers.java`, `V6__contacts_unique_phone.sql` |
| Hasła | BCrypt z siłą 12 | `config/SecurityConfig.java` |
| Role kontaktów (F1) | NONE / LOW / MEDIUM / HIGH / CRITICAL = 0 / 10 / 25 / 50 / 80 pkt, nieznany numer 0; punkty w konfiguracji `callback.priority.*`; migracja V2 przenosi stare role i dodaje CHECK; 8 testów | `domain/model/PriorityRole.java`, `config/PriorityScoringProperties.java`, `ContactRoleStrategy`, `V2__contact_roles_by_level.sql` |
| Sekret JWT (P0-4) | tylko ze zmiennej `JWT_SECRET`, bez wartości domyślnej; brak albo mniej niż 32 bajty UTF-8 = aplikacja nie startuje; klucz liczony raz; 7 testów jednostkowych | `infrastructure/security/JwtService.java`, `JwtServiceTest` |
| Bezpieczeństwo HTTP | bezstanowe sesje, CSRF wyłączone dla REST, publiczne tylko `/api/v1/auth/**` | `config/SecurityConfig.java` |
| Odbiorca zdarzenia (P0-3) | `POST /api/v1/ingestion/messages` bierze odbiorcę z tokena; w JSON-ie nie ma już `recipientUserId` (stare pole jest ignorowane); 3 testy przez HTTP z prawdziwym JWT, w tym próba wstrzyknięcia wiadomości innemu użytkownikowi | `IngestionController`, `IngestionControllerTest` |
| Potok przetwarzania | Chain of Responsibility: kroki sortowane po `getOrder()` (sanityzacja → kontakt → słowa → punktacja → zapis) | `application/pipeline/` |
| Punktacja | Strategy: lista strategii sumowana w `PriorityEvaluator`, progi 80/50/25 zgodne z READAI | `application/strategy/` |
| Dopasowanie słów (P0-8) | READAI §7.3: bez wielkości liter (`Locale pl`), bez polskich znaków (ł osobno), interpunkcja i emoji jako separatory, słowo pasuje do **początku** wyrazu („pomoc” → „pomocy”, ale „pilne” ≠ „niepilne”), liczby tylko całe („112” ≠ „1120”), frazy wielowyrazowe; duplikat słowa sprawdzany po normalizacji („pomoz” = „pomóż”), słowo bez liter i cyfr odrzucane; 27 testów | `common/text/KeywordMatcher.java`, `KeywordAnalysisStep`, `KeywordServiceImpl` |
| Outbox | wiadomość i zdarzenie Outbox zapisywane w jednej transakcji | `pipeline/step/OutboxPersistenceStep.java` |
| Model zdarzenia (P0-6) | `POST /api/v1/ingestion/events`: `eventId`, `type` (SMS / MISSED_CALL / ANSWERED_CALL / OUTGOING_CALL), `sender`, `content` (tylko SMS, obcinany do 2000 znaków), `occurredAt`; deduplikacja po (użytkownik, `eventId`) – ponowna wysyłka zwraca `DUPLICATE` z pierwotnym wynikiem, bez drugiego pusha; odebrane i wychodzące zapisywane bez priorytetu i bez Outbox; payload Outbox bez nadawcy i treści (READAI §10); migracja V7 (stare wiersze → SMS z nowym `eventId`); 9 testów przez HTTP + 3 sanityzacji | `IngestionController`, `EventIngestionService`, `domain/model/EventType.java`, `V7__event_model.sql` |
| Outbox – odczyt | pobieranie partii z `FOR UPDATE SKIP LOCKED` (bezpieczne przy wielu instancjach) | `persistence/repository/OutboxEventJpaRepository.java` |
| Kolejki | topologia RabbitMQ: exchange główny i DLX, kolejki critical, high, standard i DLQ, konwerter JSON | `config/RabbitMQConfig.java` |
| FCM | inicjalizacja Firebase z trybem symulacji (dry-run), gdy brak klucza | `config/FirebaseConfig.java`, `infrastructure/notification/` |
| Kontakty i słowa | CRUD z kontrolą właściciela rekordu (ochrona przed IDOR) | `ContactServiceImpl`, `KeywordServiceImpl` |
| Mobile – prototyp | lokalny moduł Expo w Kotlinie (SMS, stan połączeń, filtrowanie połączeń, odczyt powiadomień) i ekran testowy; kompiluje się do APK i działa na Redmi Note 7 (test 2026-11-30) | `mobile/modules/callback-sensors/`, `mobile/App.js` |
| Aplikacja mobilna (wstępna) | logowanie/rejestracja, konfiguracja kontaktów i słów przy pierwszym uruchomieniu, panel, zakładki Kontakty / Słowa / Telefon; token w expo-secure-store; sprawdzone na Redmi Note 7 z backendem na H2 | mobile/App.js, mobile/src/, docs/FRONTEND.md |
| Numer telefonu konta | rejestracja wymaga numeru; `GET` / `PUT /api/v1/users/me` zwraca i zmienia numer; migracja V4 (kolumna dopuszcza NULL dla starych kont); 4 testy | `UserController`, `UserProfileServiceImpl`, `V4__user_phone_number.sql` |
| Klient API w aplikacji (P1-9) | aplikacja trzyma access i refresh token w `SecureStore` i sama odświeża access token (na minutę przed wygaśnięciem i po 401), jedno odświeżenie naraz; nieważny refresh token wraca do ekranu logowania; wylogowanie unieważnia token na serwerze; poprawione adresy słów kluczowych (`/keywords/create`, `/keywords/get`); e-mail w panelu z `/users/me` zamiast z tokenu; zawiera nowy wygląd z branch `callBACK-mobile-styl-fiolet-zloto` | `mobile/src/api.js`, `mobile/src/session.js`, `mobile/App.js`, `AuthScreen.js` |
| Nagłówki bezpieczeństwa (P2-5) | HSTS (rok, z subdomenami, tylko po HTTPS), `nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`, CSP `default-src 'none'`; `/error` już nie `permitAll` – dozwolone tylko wewnętrzne przekierowanie na stronę błędu; usunięty zakomentowany stary kod; 3 testy | `SecurityConfig`, `SecurityHeadersTest` |
| Filtr JWT (P2-3) | `sub` w tokenie = id użytkownika (e-mail w claimie `email`); filtr jednym zapytaniem po kluczu głównym sprawdza, czy konto istnieje, i ustawia `UserPrincipal` (id, aktualny e-mail, rola); token usuniętego konta, nieznanego id i stary format → 401; 6 testów | `JwtService`, `JwtAuthenticationFilter`, `UserJpaRepository.findPrincipalById`, `JwtFilterTest`, `JwtServiceTest` |
| Logowanie w stałym czasie i e-maile (P2-2, P2-4) | nieistniejące konto też przechodzi BCrypt (hash-atrapa), więc czas odpowiedzi nie zdradza, czy konto istnieje; e-maile małymi literami przy rejestracji i logowaniu, migracja V14 poprawia istniejące konta (bez kolizji); 4 testy | `AuthServiceImpl`, `Emails`, `V14__lowercase_emails.sql`, `LoginHardeningTest` |
| Limit prób (P2-1) | kubełek tokenów Bucket4j: logowanie 10/min, rejestracja 10/h, odświeżenie 30/min na adres IP, zdarzenia 120/min na użytkownika; 429 z `Retry-After`; limity w `application.properties`; 4 testy | `RateLimitFilter`, `RateLimitProperties`, `SecurityConfig`, `RateLimitTest` |
| Refresh tokeny (P1-8) | access token 15 min, refresh token 30 dni, jednorazowy, z rotacją; w bazie tylko skrót SHA-256; ponowne użycie zużytego tokenu unieważnia całą rodzinę (to logowanie); `POST /api/v1/auth/refresh` i `/logout`; brak lub wygasły access token → 401 zamiast 403; sprzątanie wygasłych co godzinę; migracja V13; 9 testów | `RefreshTokenService`, `RefreshTokenEntity`, `AuthServiceImpl`, `AuthController`, `SecurityConfig`, `V13__refresh_tokens.sql`, `RefreshTokenTest` |
| Reguły powiadomień (P1-6) | dźwięk, wibracja i omijanie „Nie przeszkadzać” osobno dla każdego poziomu; wartości domyślne z READAI §8.1, w bazie tylko zmienione poziomy; omijanie DND tylko dla CRITICAL/HIGH (też CHECK w bazie); `GET` / `PUT` / `DELETE /api/v1/notification-rules/{level}`; reguła trafia do danych pusha; migracja V12 (stara nieużywana tabela zastąpiona); 7 testów | `NotificationRule`, `NotificationRuleService`, `NotificationRuleController`, `V12__notification_rules_per_level.sql`, `NotificationRuleTest` |
| Ponawianie i DLQ (P1-3) | konsument ponawia 3 razy co 1 / 2 / 4 s, potem wiadomość trafia do `callback.queue.dlq`; Outbox wysyła całą paczkę i dopiero potem czeka na potwierdzenia (łącznie do 5 s); wiadomość zwrócona przez brokera (brak kolejki) zostaje do ponowienia; `ReturnsCallback` loguje zwroty; 5 testów | `application.properties`, `OutboxEventPublisher`, `RabbitMQConfig`, `OutboxEventPublisherTest` |
| Urządzenia i FCM (P1-5) | `POST` / `DELETE /api/v1/users/me/devices` (token w treści); tabela `user_devices` (V11), token unikalny – przy zmianie konta przechodzi na nowe; push na wszystkie urządzenia odbiorcy z `channelId` per poziom; nieaktualny token usuwany, chwilowy błąd FCM rzucany dalej do ponowienia, brak urządzeń = push pominięty; 9 testów | `DeviceController`, `DeviceService`, `FcmGateway`, `FcmNotificationService`, `V11__user_devices.sql`, `DeviceAndFcmTest` |
| Payload pusha (P1-4, P2-7) | jeden typ `PushPayload` (EVENT / REMINDER) budowany przez `ObjectMapper`; tylko identyfikatory, poziom i liczniki – bez nadawcy i treści; FCM jako wiadomość z samymi danymi, priorytet „high” dla CRITICAL/HIGH; logi konsumenta i FCM bez danych osobowych; 2 testy (Outbox i przechwycone logi) | `PushPayload`, `NotificationQueueConsumer`, `FcmNotificationService`, `PushPayloadPrivacyTest` |
| SMS-y operatora (P1-14) | SMS „Numer X dzwonil do Ciebie…” rozpoznawany po zwrocie operatora i numerze nadawcy w treści; liczony jak nieodebrane połączenie, bez słów kluczowych; w oknie ±2 min dołączany do połączenia lub innego SMS-a operatora od tego numeru (status `MERGED`, bez pusha i przypomnienia), w dowolnej kolejności; migracja V10; 20 testów | `MissedCallMergeStep`, `MissedCallNotices`, `V10__missed_call_notices.sql`, `MissedCallNoticeTest`, `MissedCallNoticesTest` |
| Przypomnienia (P1-2) | zdarzenie CRITICAL/HIGH otwiera przypomnienie, jedno na osobę (grupowanie, poziom = najwyższy); monitor co 30 s wysyła push przez Outbox co 5 min (CRITICAL) / 30 min (HIGH), HIGH wygasa po 12 h – wszystko w konfiguracji; `GET /reminders`, `POST /reminders/{id}/answer` (YES/CALLED_BACK zamyka, NO tylko zapis); auto-zamykanie odebranym i wychodzącym połączeniem; migracja V9; 21 testów | `ReminderService`, `ReminderMonitor`, `ReminderStep`, `ReminderController`, `V9__reminders.sql`, `ReminderFlowTest` |
| Kody błędów API (P1-7) | 400 dane, 401 złe logowanie, 404 brak lub cudzy rekord i zły adres, 405, 409 duplikat (e-mail, numer, słowo kluczowe, UNIQUE w bazie), 415; 500 tylko dla awarii; wszystkie z `{message, fields}`; 11 testów przez HTTP | `ApiExceptionHandler`, `NotFoundException`, `ConflictException`, `InvalidCredentialsException`, `ErrorStatusCodesTest` |
| Słowa od nieznanych numerów (P0-7) | ustawienie `keywordsFromUnknownNumbers` (domyślnie wyłączone) w `GET /users/me` i `PUT /users/me/settings`; `KeywordAnalysisStep` pomija słowa dla nadawcy spoza kontaktów, gdy opcja jest wyłączona; kontakt NONE ma słowa zawsze; migracja V8; scenariusze S1–S8 z READAI §3 jako testy 1:1 przez HTTP (`PriorityScenariosTest`, 12 testów) | `KeywordAnalysisStep`, `UserProfileServiceImpl`, `V8__user_keywords_from_unknown_numbers.sql`, `PriorityScenariosTest` |
| Repozytorium | aplikacja mobilna śledzona w głównym repo (bez zagnieżdżonego `.git`); build modułu natywnego w `.gitignore` | `mobile/` |

---

## 2. Do zrobienia

### P0 – najpierw

| ID | Zadanie | Dlaczego | Obszar |
|---|---|---|---|
| P0-1 | Dokończyć test na telefonie (większość zrobiona 2026-11-30, wyniki w `SPIKE.md`): SMS przy zamkniętej aplikacji **z włączonym Autostartem**, SMS wieloczęściowy, numer zastrzeżony, połączenie wychodzące; po P0-2 – czy odczyt `CallLog` podaje numer i typ (MISSED / REJECTED) | brakuje odpowiedzi, czy SMS-y docierają do zamkniętej aplikacji | mobile |
| P0-2 | Uprościć prototyp według wyników testu: usunąć RCB (`CellBroadcastProbeReceiver`, `RECEIVE_EMERGENCY_BROADCAST`, klasyfikacja „cellbroadcast”) i odczyt powiadomień (D); **zostawić C** (jedyne źródło działające bez Autostartu); po przejściu B do IDLE odczytać ostatni wpis `CallLog` (numer, typ MISSED / REJECTED / INCOMING / OUTGOING, czas trwania) – to daje też połączenia wychodzące | B nie podaje numeru na MIUI, D zmienia treść SMS-ów, RCB poza zakresem | mobile |

### P1 – rdzeń tematu

| ID | Zadanie | Dlaczego | Obszar |
|---|---|---|---|
| P1-1 | Testy jednostkowe klasyfikacji: scenariusze S1–S8 i przypadki skrajne z READAI §9 | temat wymaga testów poprawności klasyfikacji | backend |
| ~~P1-2~~ | ~~Monitor przypomnień~~ – zrobione 2026-12-12 (sekcja 1, „Przypomnienia”). Zostaje do etapu 6: prawdziwy push FCM z payloadu `REMINDER` (dziś konsument tylko loguje) | rdzeń tematu: „czas od ostatniej interakcji” | backend |
| ~~P1-3~~ | ~~RabbitMQ: retry z rosnącym odstępem i DLQ, `ReturnsCallback`, potwierdzenia publikacji bez czekania po 5 s na każde zdarzenie~~ – zrobione 2026-12-12 (sekcja 1, „Ponawianie i DLQ”) | dziś błąd FCM zapętla wiadomość w kolejce | backend |
| ~~P1-4~~ | ~~Payload Outbox budowany przez `ObjectMapper`; push niesie tylko `messageId` i poziom~~ – zrobione 2026-12-12 (sekcja 1, „Payload pusha”) | dziś push ma zawsze tytuł „Nieznany”; prywatność treści | backend |
| ~~P1-5~~ | ~~Rejestracja tokena urządzenia i prawdziwa wysyłka FCM z kanałem zależnym od priorytetu~~ – zrobione 2026-12-12 (sekcja 1, „Urządzenia i FCM”; endpoint `POST /api/v1/users/me/devices`). Do sprawdzenia z prawdziwym kluczem Firebase i telefonem | bez tego push nigdy nie dotrze | backend |
| ~~P1-6~~ | ~~Reguły powiadomień: dźwięk, wibracja, omijanie DND per poziom – API i domyślne wartości~~ – zrobione 2026-12-12 (sekcja 1, „Reguły powiadomień”) | temat: „różnicowanie sposobu powiadamiania” | backend |
| ~~P1-7~~ | ~~Globalna obsługa wyjątków (400 / 404 / 409 zamiast 500)~~ – zrobione 2026-12-12 (sekcja 1, „Kody błędów API”) | czytelne błędy dla aplikacji mobilnej | backend |
| ~~P1-8~~ | ~~Refresh tokeny z rotacją, krótki access token~~ – zrobione 2026-12-12 (sekcja 1, „Refresh tokeny”) | telefon wysyła zdarzenia w tle; 24-godzinny token bez odświeżania to przerwy w działaniu | backend |
| ~~P1-9~~ | ~~Aplikacja mobilna – fundamenty: development build, nawigacja, klient API z odświeżaniem tokena, `SecureStore`, logowanie i rejestracja~~ – zrobione 2026-12-12 (sekcja 1, „Klient API w aplikacji”; sprawdzone na Redmi Note 7) | | mobile |
| P1-10 | Aplikacja mobilna – przechwytywanie: moduł natywny → lokalny bufor → wysyłka do backendu z ponowieniami | | mobile |
| P1-11 | (Wersja minimalna w F3, sekcja 3.1.) Aplikacja mobilna – ekrany: kontakty z rolami, słowa kluczowe z poziomami, ustawienia powiadomień | | mobile |
| P1-12 | Aplikacja mobilna – powiadomienia: kanały Androida per poziom (dźwięk, wibracja, DND), odbiór FCM, akcje „Tak / Nie / Oddzwoniłem”, lista otwartych przypomnień | | mobile |
| ~~P1-14~~ | ~~SMS-y operatora o nieodebranym połączeniu dołączane do połączenia~~ – zrobione 2026-12-12 (sekcja 1, „SMS-y operatora”). Do sprawdzenia na telefonie: treści SMS-ów innych operatorów niż w teście | bez tego jedno połączenie od babci daje 3 zdarzenia CRITICAL | backend |
| P1-15 | Aplikacja mobilna – ekran „Czy CallBACK będzie działać?”: sprawdzenie uprawnień, roli Call Screening, Autostartu MIUI i ograniczeń baterii, z przyciskami do ustawień | test pokazał, że bez Autostartu SMS przepada bezpowrotnie | mobile |
| P1-13 | Lokalny alarm bez internetu (READAI §8.6): lokalna lista numerów CRITICAL, alarm i przypomnienia na telefonie, gdy serwer nie potwierdzi zdarzenia w ~10 s; przekazanie do serwera po powrocie sieci z tym samym `eventId` | system nie może zawieść przy braku sieci | mobile |

### P2 – bezpieczeństwo i jakość

| ID | Zadanie | Obszar |
|---|---|---|
| ~~P2-1~~ | ~~Limit prób (Bucket4j) na logowaniu, rejestracji i przyjmowaniu zdarzeń (429)~~ – zrobione 2026-12-12 (sekcja 1, „Limit prób”) | backend |
| ~~P2-2~~ | ~~Ochrona przed atakiem czasowym przy logowaniu (porównanie z hashem-atrapą dla nieistniejącego konta)~~ – zrobione 2026-12-12 (sekcja 1, „Logowanie w stałym czasie”) | backend |
| ~~P2-3~~ | ~~Filtr JWT sprawdza, czy użytkownik istnieje; `userId` w tokenie zamiast dodatkowego zapytania po e-mailu~~ – zrobione 2026-12-12 (sekcja 1, „Filtr JWT”) | backend |
| ~~P2-4~~ | ~~E-maile normalizowane do małych liter~~ – zrobione 2026-12-12 (V14, sekcja 1, „Logowanie w stałym czasie”) | backend |
| ~~P2-5~~ | ~~Nagłówki bezpieczeństwa (HSTS, nosniff, X-Frame-Options), usunąć `permitAll` dla `/error`~~ – zrobione 2026-12-12 (sekcja 1, „Nagłówki bezpieczeństwa”) | backend |
| P2-6 | Dane dostępowe do `.env` (poza repozytorium), porty bazy i brokera tylko na 127.0.0.1, `show-sql=false`, logi Flyway na INFO | infrastruktura |
| ~~P2-7~~ | ~~Treść SMS-a nie trafia do logów (dziś log `FCM DRY-RUN` wypisuje treść)~~ – zrobione 2026-12-12 razem z P1-4 | backend |
| P2-8 | Testy integracyjne na Testcontainers (PostgreSQL, RabbitMQ) zamiast H2; test „kontroler → baza → broker”, test wyłączenia brokera, test DLQ | backend |
| P2-9 | `Dockerfile` backendu i usługa w `docker-compose.yml` | infrastruktura |
| P2-10 | Testy wydajności w Docker Compose (przepustowość, czas od zdarzenia do pusha) | testy |

### P3 – porządki i dokumentacja

| ID | Zadanie | Obszar |
|---|---|---|
| P3-1 | Ujednolicić REST: `POST/GET /api/v1/keywords` zamiast `/create` i `/get`; usunąć testowy `HealthController` | backend |
| P3-2 | Ujednolicić limity i nazwy w DTO, encjach, bazie i `docs/API.md` (imię 150, telefon 30, pole `keyword`) | backend, docs |
| P3-3 | Decyzja w sprawie `is_regex` i `is_active`: usunąć regex (i problem ReDoS) albo zaimplementować; przełączanie aktywności słowa | backend |
| P3-4 | Usunąć zakomentowany kod i komentarze typu „tu była luka”; użyć albo usunąć `UserPrincipal` | backend |
| P3-5 | `.gitattributes` z jednolitymi końcami linii | repo |
| P3-6 | Diagramy UML: C4 (kontenery), sekwencja przyjęcia zdarzenia, sekwencja przypomnień; aktualizacja ERD i przypadków użycia | docs |
| P3-7 | README: instrukcja uruchomienia całości (Docker, Gradle, Expo / APK), zmienne środowiskowe, linki do dokumentów | docs |
| P3-8 | `TimeWindowStrategy` (np. godziny nocne) – opcjonalnie, jeśli zostanie czas | backend |
| P3-9 | Usunąć `backend/HELP.md` (szablon ze Spring Initializr) | repo |

---

## 3. Proponowana kolejność

Etapy są ułożone tak, żeby każdy kończył się czymś działającym i nie trzeba było przerabiać wcześniejszej pracy.

### 3.1. Wstawka: wstępny frontend przed resztą backendu (decyzja 2026-12-05)

**Dlaczego:** żeby jak najszybciej mieć działającą całość do pokazania (aplikacja + backend), na wypadek gdyby reszty nie udało się zrobić na czas. To **świadome odejście** od kolejności z tabeli 3.2. Backend nie jest porzucony: po wstawce wracamy do niego w punkcie opisanym niżej.

| Krok | Zawartość | Branch | Uwagi |
|---|---|---|---|
| ~~F0~~ ✅ | Etap 0: `mobile/` w głównym repo – usunąć wewnętrzne `mobile/.git` (jeden automatyczny commit z create-expo-app, bez zdalnego repo), zacommitować aplikację i prototyp czujników | `callBACK-etap0-mobile-w-repo` | zrobione 2026-12-05 |
| ~~F1~~ ✅ | Backend, mały wycinek P0-7: role kontaktów NONE / LOW / MEDIUM / HIGH / CRITICAL zamiast FAMILY / MANAGEMENT / CLIENT / STANDARD (enum + migracja V2) i punkty 0/10/25/50/80 w `ContactRoleStrategy` | `callBACK-role-kontaktow` | zrobione 2026-12-05; migracja V2 sprawdzona na PostgreSQL 2026-12-09 |
| ~~F2~~ ✅ | P1-9 w wersji minimalnej: klient API, logowanie i rejestracja, token w `SecureStore`, nawigacja zakładkami bez biblioteki | `callBACK-mobile-wstepny-frontend` | zrobione 2026-12-07; bez refresh tokenów (P1-8) |
| ~~F3~~ ✅ | P1-11 w wersji minimalnej: kontakty (lista, dodaj, edytuj, usuń, rola) i słowa kluczowe (lista, dodaj, usuń, poziom), konfiguracja przy pierwszym uruchomieniu, panel główny | `callBACK-mobile-wstepny-frontend` | zrobione 2026-12-07; opis w `docs/FRONTEND.md` |
| ~~F4~~ ✅ | Zakładka „Telefon” z prototypem (uprawnienia, podgląd SMS-ów i połączeń) | `callBACK-mobile-wstepny-frontend` | zrobione 2026-12-07; tylko podgląd lokalny |

**Czego wstawka celowo NIE robi:** wysyłki zdarzeń z telefonu na serwer (P1-10), powiadomień i przypomnień (P1-12, P1-2), lokalnego alarmu (P1-13), ekranu kontroli ustawień (P1-15). Wszystkie wymagają backendu z etapów 2–6.

**Co trzeba będzie później dorobić we frontendzie:** obsługa nowego modelu zdarzenia (P0-6), ~~refresh tokeny (P1-8)~~ (zrobione w P1-9, 2026-12-12), ekrany potwierdzeń przypomnień (P1-12). Ekrany z F2–F3 powinny je przyjąć bez przepisywania.

### Punkt powrotu do backendu

Po F4 wracamy do **etapu 2, zadanie P0-3** (odbiorca zdarzenia z tokena, nie z JSON-a), a potem dalej według tabeli 3.2.

Warunek wstępny: na `main` musi być potok przetwarzania i konfiguracja RabbitMQ. Dziś leżą na branchach, które porządkuje autor:

| Branch | Zawartość | Stan 2026-12-09 |
|---|---|---|
| `callBACK-lancuch-odpowiedzialnosci-dla-potoku-wejsciowego` | potok, `IngestionController`, Outbox | ✅ przeniesiony na `main` i scalony (PR #6); po scaleniu poprawiony w `callBACK-boot4-po-scaleniu` |
| `callBACK-rabbtmq-config` | RabbitMQ, FCM, publikowanie Outbox | ✅ scalony (PR #9); po scaleniu poprawiony w `callBACK-rabbitmq-jackson3` (Jackson 3, konwerter, DLQ) |

Pełna ścieżka działa: `/ingestion/events` → potok → Outbox → RabbitMQ → konsument → FCM (dry-run bez klucza Firebase).

Znane braki po scaleniu RabbitMQ (do etapu 6):
- payload w Outbox celowo nie ma nadawcy ani treści (READAI §10: push niesie tylko id zdarzenia i poziom). `NotificationQueueConsumer` i `FcmNotificationService` nadal próbują je czytać i logują „Nieznany” – do przebudowy przy pushu (etap 6): treść push z typu i poziomu, szczegóły aplikacja pobiera po `messageId`;
- `OutboxEventPublisher` używa `Confirm.isAck()`, oznaczonego w Spring AMQP 4 do usunięcia.

Zmiany w etapach 2–4 wynikające ze wstawki:
- **Etap 3:** P0-5 (E.164 + UNIQUE) zrobione jako V5 i V6 (2026-12-09). Model zdarzenia (P0-6) zrobiony jako **V7** (2026-12-09); ustawienie „słowa od nieznanych numerów” zrobione w P0-7 jako V8 (2026-12-12); przypomnienia (P1-2) jako V9 (2026-12-12); SMS-y operatora (P1-14) jako V10 (2026-12-12); urządzenia (P1-5) jako V11 (2026-12-12); reguły powiadomień (P1-6) jako V12 (2026-12-12); refresh tokeny (P1-8) jako V13 (2026-12-12); e-maile małymi literami (P2-4) jako V14 (2026-12-12); kolejna wolna migracja: V15. `ContactLookupStep` korzysta z `ContactMatcher.findBySender` (2026-12-09).
- **Etap 4 (P0-7):** zrobione (2026-12-12). Punkty ról (F1), poziomy słów 25/40/55 i „najsilniejsze słowo zamiast sumy” z 2026-12-07, opcja „słowa od nieznanych numerów” z 2026-12-12; scenariusze S1–S8 mają testy 1:1.
- **Etap 2 (P1-7):** podstawowy `ApiExceptionHandler` jest; zostaje rozróżnienie 404 / 409 (własne wyjątki zamiast `IllegalArgumentException`).

### 3.2. Kolejność etapów

| Etap | Zawartość | Uwagi |
|---|---|---|
| ~~0. Porządek w repo~~ ✅ | `mobile/` w głównym repo (F0, branch `callBACK-etap0-mobile-w-repo`); dokumenty na `callBACK-dokumentacja-readai-roadmap` | zrobione 2026-12-05 |
| 1. Telefon | P0-2, potem dokończenie P0-1 (telefon z SIM już działa) | można robić równolegle z etapem 2 |
| ~~2. Krytyczne bezpieczeństwo~~ ✅ | ~~P0-3~~ (zrobione), ~~P0-4~~ (zrobione), ~~P1-7~~ (zrobione) | małe zmiany, duży zysk |
| 3. Model danych v2 | ~~P0-5~~ (zrobione: V5, V6), ~~P0-6~~ (zrobione: V7), P3-2 | po wyniku etapu 1 |
| 4. Silnik klasyfikacji | ~~P0-7~~ (zrobione: V8, testy S1–S8), ~~P0-8~~ (zrobione), P1-1 | testy S1–S8 od razu, to materiał do rozdziału z weryfikacją |
| ~~5. Przypomnienia~~ ✅ | ~~P1-2~~ (zrobione: V9), ~~P1-14~~ (zrobione: V10) | serce tematu |
| ~~6. Kolejki i push~~ ✅ | ~~P1-3~~ (zrobione), ~~P1-4~~ (zrobione), ~~P1-5~~ (zrobione: V11), ~~P1-6~~ (zrobione: V12), ~~P2-7~~ (zrobione) | prawdziwa wysyłka FCM do sprawdzenia z kluczem Firebase i telefonem |
| ~~7. Domknięcie uwierzytelniania~~ ✅ | ~~P1-8~~ (zrobione: V13), ~~P2-1~~ (zrobione), ~~P2-2~~ (zrobione), ~~P2-3~~ (zrobione), ~~P2-4~~ (zrobione: V14), ~~P2-5~~ (zrobione) | przed aplikacją mobilną, bo ona korzysta z refresh tokenów |
| 8. Aplikacja mobilna | ~~P1-9~~ (zrobione), P1-10 – P1-13, P1-15 | P1-13 po P1-10 i P1-12 |
| 9. Środowisko i testy systemowe | P2-6, P2-8, P2-9, P2-10 | wyniki do rozdziału z testami |
| 10. Dokumentacja i porządki | P3-1, P3-3 – P3-9 | |

---

## 4. Poza zakresem (decyzje)

| Co | Dlaczego | Data |
|---|---|---|
| Alerty RCB / Cell Broadcast | „Wiadomość zagrożeniowa” to SMS ze słowem alarmowym; Android i tak nie udostępnia alertów zwykłym aplikacjom | 2026-11-30 |
| Przypomnienia „nie kontaktowaliście się od N dni” | „Czas od ostatniej interakcji” = brak reakcji na konkretne zdarzenie | 2026-11-30 |
| iOS | brak dostępu do SMS-ów i połączeń | 2026-11-29 |
| Google Play | zasady sklepu nie dopuszczają uprawnień SMS i rejestru połączeń w takiej aplikacji; instalacja z APK | 2026-11-29 |
| Architektura heksagonalna | projekt ma architekturę warstwową i tak go opisujemy | 2026-11-29 |

---

## 5. Dziennik zmian

| Data | Zmiana |
|---|---|
| 2026-12-12 | P1-9 (branch `callBACK-p1-9-klient-api`, na bazie `callBACK-mobile-styl-fiolet-zloto` z dołączonym `main`): klient API z odświeżaniem tokenu w aplikacji mobilnej. Tokeny w `SecureStore`, odświeżanie na minutę przed wygaśnięciem i po 401 (jedno naraz – refresh token jest jednorazowy), koniec sesji → ekran logowania, wylogowanie przez `/auth/logout`. Poprawione adresy słów kluczowych i e-mail z `/users/me` (od P2-3 `sub` w tokenie to id). Sprawdzone na Redmi Note 7 z backendem na komputerze (`adb reverse`, baza tymczasowa): rejestracja, konfiguracja, dodanie słów, odświeżenie tokenu w tle. Branch zawiera też nowy wygląd (fiolet, biel, złoto) – osobny PR stylu nie jest już potrzebny. P1-7 oznaczone jako zrobione w tabeli etapów (pomyłka z 2026-12-12). |
| 2026-12-12 | P2-5 (branch `callBACK-p2-5-naglowki`, na bazie P2-3): nagłówki bezpieczeństwa w `SecurityConfig` (HSTS rok + subdomeny, nosniff, X-Frame-Options DENY, Referrer-Policy no-referrer, CSP `default-src 'none'; frame-ancestors 'none'`). `requestMatchers("/error").permitAll()` zastąpione `dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()`. Usunięty zakomentowany stary łańcuch filtrów. Testy: 199. Etap 7 zamknięty. |
| 2026-12-12 | P2-3 (branch `callBACK-p2-3-filtr-jwt`, na bazie P2-2): access token ma `sub` = id użytkownika i claim `email`; `JwtService.parse` zwraca `TokenClaims` (pusty wynik dla złego, wygasłego i starego tokenu). `JwtAuthenticationFilter` ładuje `UserPrincipal` jednym zapytaniem po kluczu głównym (projekcja, bez encji) – usunięte konto nie przejdzie. `Principal.getName()` to nadal e-mail, więc kontrolery i serwisy bez zmian. Testy: 196. |
| 2026-12-12 | P2-2 i P2-4 (branch `callBACK-p2-2-logowanie-staly-czas`, na bazie P2-1): logowanie sprawdza hasło BCryptem także dla nieistniejącego konta (hash-atrapa liczony przy starcie tym samym koderem); `Emails.normalize` (strip + małe litery, `Locale.ROOT`) przy rejestracji i logowaniu; migracja V14 zmienia istniejące adresy na małe litery, pomijając konta, które by się zderzyły. Testy: 191 (w tym pomiar: nieznany e-mail odpowiada podobnie długo jak złe hasło). Kolejna wolna migracja: V15. |
| 2026-12-12 | P2-1 (branch `callBACK-p2-1-limit-prob`, na bazie P1-8): limit prób. Zależności `bucket4j_jdk17-core` 8.23.0 i Caffeine (kubełki wygasają po 2 h bez użycia, maks. 100 000). `RateLimitFilter` za filtrem JWT (nie jako bean – inaczej wykonałby się przed Spring Security): logowanie, rejestracja, odświeżenie na IP, zdarzenia na użytkownika; po przekroczeniu 429 z `Retry-After` i JSON jak inne błędy. W testach wyłączony (`callback.rate-limit.enabled=false`), sprawdza go `RateLimitTest`. Testy: 187. |
| 2026-12-12 | P1-8 (branch `callBACK-p1-8-refresh-tokeny`): refresh tokeny z rotacją. Migracja V13 `refresh_tokens` (skrót SHA-256, `family_id`, `expires_at`, `revoked_at`, `replaced_by_id`). Access token skrócony z 24 h do 15 min (`application.security.jwt.expiration=900000`), refresh token 30 dni (`application.security.refresh-token.ttl`). Odpowiedź logowania i rejestracji: `accessToken`, `refreshToken`, `tokenType`, `expiresIn`, `refreshExpiresIn` (pole `accessToken` bez zmian – aplikacja działa dalej). Nowe `POST /api/v1/auth/refresh` i `/logout`. Ponowne użycie zużytego tokenu → unieważnienie rodziny (wykrycie kradzieży). Zmiana kodu: brak lub nieważny access token daje teraz 401 z `WWW-Authenticate: Bearer` (było 403) – aplikacja mobilna obsługuje oba kody. Testy: 183. Kolejna wolna migracja: V14. |
| 2026-12-12 | P1-6 (branch `callBACK-p1-6-reguly-powiadomien`, na bazie P1-3): reguły powiadomień per poziom. Migracja V12: nieużywana tabela `notification_rules` z V1 (model „od poziomu `min_priority`”) zastąpiona tabelą z regułą dla każdego poziomu – `UNIQUE (user_id, level)`, CHECK dla wartości i dla `override_dnd` tylko przy CRITICAL/HIGH. Wartości domyślne w kodzie (`NotificationRule.defaultFor`, READAI §8.1), w bazie tylko poziomy zmienione przez użytkownika. `GET /api/v1/notification-rules`, `PUT` / `DELETE /{level}` (DELETE = przywrócenie domyślnych). `FcmNotificationService` dodaje do danych pusha `sound`, `vibration`, `overrideDnd`. Naprawione przy okazji: testy łączyły się z RabbitMQ po wznowieniu wstrzymanego kontekstu (Spring Framework 7) – `spring.test.context.cache.pause=never` (notatki §1.20). Testy: 174. Etap 6 zamknięty. Kolejna wolna migracja: V13. |
| 2026-12-12 | P1-3 (branch `callBACK-p1-3-retry-dlq`, na bazie P1-5): ponawianie w konsumencie przez wbudowany mechanizm Spring Boot 4 (`spring.rabbitmq.listener.simple.retry.*`: 3 ponowienia, 1 s × 2, maks. 10 s), potem `RejectAndDontRequeueRecoverer` i DLX → `callback.queue.dlq`. `OutboxEventPublisher`: najpierw wysyła paczkę (do 50), potem czeka na wszystkie potwierdzenia łącznie do 5 s (wcześniej do 5 s na każde zdarzenie po kolei); wiadomość potwierdzona, ale zwrócona przez brokera (`getReturned()`), nie jest oznaczana jako wysłana. `ReturnsCallback` w `RabbitTemplate`. Testy: 167 (`OutboxEventPublisherTest`: 5). Na prawdziwym RabbitMQ: zepsuta wiadomość w kolejce CRITICAL → 3 ponowienia → DLQ po ok. 12 s (`x-death`); zdarzenie przez API → push na zarejestrowane urządzenie (tryb symulacji). |
| 2026-12-12 | P1-5 (branch `callBACK-p1-5-tokeny-fcm`, na bazie P1-4): tokeny FCM urządzeń. Migracja V11 `user_devices` (token UNIQUE). `POST /api/v1/users/me/devices` (rejestracja / odświeżenie; token innego konta przechodzi na zalogowanego) i `DELETE` (wylogowanie, token w treści, nie w adresie) – zamiast `/users/device-token` z planu, dla spójności z `/users/me`. `FcmGateway` oddziela Firebase Admin SDK od logiki: wynik SENT / DRY_RUN / INVALID_TOKEN, chwilowy błąd jako wyjątek. `FcmNotificationService` wysyła na wszystkie urządzenia, usuwa nieaktualne tokeny (UNREGISTERED, INVALID_ARGUMENT, SENDER_ID_MISMATCH), a po chwilowym błędzie rzuca wyjątek dopiero po obsłużeniu pozostałych urządzeń; `channelId` per poziom w danych. Testy: 162. Prawdziwa wysyłka wymaga pliku `firebase-service-account.json` – bez niego tryb symulacji. Kolejna wolna migracja: V12. |
| 2026-12-12 | P1-4 i P2-7 (branch `callBACK-p1-4-payload-pusha`): `PushPayload` – jeden format dla pusha zdarzenia (`kind=EVENT`: `messageId`, `eventType`) i przypomnienia (`kind=REMINDER`: `reminderId`, liczniki, `firstEventAt`), serializowany przez `ObjectMapper` zamiast `String.format`; bez nadawcy i treści. Konsument czyta `PushPayload` zamiast szukać pól `sender`/`content` (stąd brał się „Nieznany”), loguje tylko identyfikatory. `FcmNotificationService`: wiadomość FCM z samymi danymi (bez tytułu z nadawcą i treści SMS-a w `notification`), priorytet „high” dla CRITICAL/HIGH. Payload zdarzenia nie ma już `eventId` ani `score` (READAI §10: identyfikator i poziom). Przy okazji: niestabilny test z P1-2 (porównanie czasu w nanosekundach z czasem z bazy w mikrosekundach). Testy: 153. |
| 2026-12-12 | P1-14 (branch `callBACK-p1-14-sms-operatora`): SMS-y operatora o nieodebranym połączeniu (READAI §9, SPIKE). Rozpoznawanie (`MissedCallNotices`): zwrot operatora („dzwonił do Ciebie”, „próbował się połączyć”, „nie nagrał wiadomości”, „nieodebrane połączenie”, „missed call”) **i** numer nadawcy w treści – zwykły SMS „dzwoniłam do ciebie, POMOCY” zachowuje słowa kluczowe. Krok `MissedCallMergeStep` (25): SMS operatora liczony jak nieodebrane połączenie bez słów kluczowych; w oknie ±2 min (`callback.missed-call-merge.window`) dołączany do połączenia lub SMS-a operatora z tego numeru – status `MERGED`, bez pusha i przypomnienia, w dowolnej kolejności przyjścia; dwa prawdziwe połączenia nie są łączone. Migracja V10: `missed_call_notice`, `merged_into_id`. Odpowiedź z `missedCallNotice` i `mergedIntoEventId`. Testy: 151. Na PostgreSQL: połączenie + 2 SMS-y operatora = 1 zdarzenie CRITICAL (2 pushe zamiast 4 z osobnym SMS-em babci), licznik przypomnienia 1 połączenie. Etap 5 zamknięty. Kolejna wolna migracja: V11. |
| 2026-12-12 | P1-2 (branch `callBACK-p1-2-przypomnienia`): przypomnienia według READAI §8. Migracja V9: tabele `reminders` (jedno otwarte na osobę – częściowy indeks UNIQUE, `@Version`), `reminder_responses` (historia, także „Nie”), kolumna `incoming_messages.reminder_id`; usunięta nieużywana tabela `interaction_sla_records` z V1 (zakładała przypomnienie na zdarzenie, a nie na osobę). Nowy krok potoku `ReminderStep` (kolejność 60); cały potok w jednej transakcji. `ReminderMonitor` (`@Scheduled`, SKIP LOCKED jak Outbox) zapisuje push `REMINDER_DUE` do Outbox, bez nadawcy i treści. Parametry `callback.reminders.*` (5 min / 30 min / HIGH 12 h / CRITICAL bez limitu). `GET /api/v1/reminders`, `POST /api/v1/reminders/{id}/answer`. Na PostgreSQL znaleziony i poprawiony błąd: `run()` wołał `processDue()` w tej samej klasie z pominięciem `@Transactional` (notatki §1.19). Testy: 131 (`ReminderFlowTest`: 21). Na PostgreSQL + RabbitMQ: V9, grupowanie SMS + nieodebrane, 2 przypomnienia w 25 s przy interwale 10 s przez kolejkę CRITICAL, „Nie” zapisane, połączenie wychodzące zamyka i zatrzymuje przypomnienia. Kolejna wolna migracja: V10. |
| 2026-12-12 | Reszta P1-7 (branch `callBACK-p1-7-kody-bledow`): własne wyjątki zamiast `IllegalArgumentException` w serwisach. `NotFoundException` → 404 (brak użytkownika, kontaktu, słowa; cudzy rekord daje ten sam komunikat co nieistniejący), `ConflictException` → 409 z polem formularza (duplikat e-maila przy rejestracji, numeru w kontaktach, słowa kluczowego – wcześniej 400), `InvalidCredentialsException` → 401 przy złym logowaniu (wcześniej 400), `DataIntegrityViolationException` (UNIQUE w bazie przy równoczesnych zapisach) → 409 zamiast 500. Aplikacja mobilna bez zmian – pokazuje `message`/`fields` niezależnie od kodu. `ErrorStatusCodesTest` (7 testów przez HTTP). Testy: 110. P1-7 zamknięte. |
| 2026-12-12 | Część P1-7 (branch `callBACK-bledy-404-405`, na bazie P0-7): `ApiExceptionHandler` obsługuje błędy samego żądania HTTP – nieistniejący adres → 404 (`NoResourceFoundException`), zła metoda → 405 z nagłówkiem `Allow`, treść inna niż JSON → 415. Wcześniej łapał je ogólny `Exception` i zwracał 500 z wpisem błędu w logu (błąd znaleziony przy P0-8). `ApiExceptionHandlerTest` (4 testy przez MockMvc z JWT). Testy: 103. |
| 2026-12-12 | P0-7 (branch `callBACK-p0-7-slowa-od-nieznanych`): ustawienie „słowa kluczowe od nieznanych numerów”, domyślnie wyłączone (READAI §7.2). Migracja V8 `users.keywords_from_unknown_numbers BOOLEAN NOT NULL DEFAULT FALSE`. `PUT /api/v1/users/me/settings`, pole w `GET /users/me`. `KeywordAnalysisStep` pomija słowa, gdy nadawca nie jest kontaktem i opcja jest wyłączona (numer zastrzeżony = nieznany); kontakt NONE ma słowa zawsze. `PriorityScenariosTest`: S1–S8 z READAI §3 1:1 przez HTTP + NONE, numer zastrzeżony, przełączanie i walidacja ustawienia. Testy: 99. Na PostgreSQL: V8, S5 → CRITICAL 80, S7 → LOW 0, S8 → HIGH 55. Kolejna wolna migracja: V9. |
| 2026-12-12 | P0-8 (branch `callBACK-p0-8-dopasowanie-slow`): `KeywordMatcher` – normalizacja (małe litery `pl`, NFD bez znaków diakrytycznych, „ł”→„l” osobno), podział na wyrazy po znakach innych niż litery i cyfry, dopasowanie po początku wyrazu, liczby jako całe wyrazy, frazy jako kolejne wyrazy. `KeywordAnalysisStep` normalizuje treść raz na SMS. `KeywordServiceImpl`: duplikat po normalizacji i odrzucenie słowa bez liter/cyfr – błąd 400 pod polem `keyword`. Testy: 87 (`KeywordMatcherTest`, `KeywordServiceImplTest`, scenariusz w `IngestionControllerTest`). Na PostgreSQL z RabbitMQ: „POMOZ!!!” od kontaktu LOW przy słowie „pomóż” (55) → 65 HIGH, „to niepilne” → 10 LOW, „pilnego” → HIGH. **Środowisko:** lokalna usługa Windows „RabbitMQ” zajmowała `0.0.0.0:5672`, więc `localhost` trafiał do niej zamiast do kontenera (odmowa logowania `callback_user`) – usługa zatrzymana przez autora. **Znaleziony błąd (poza zakresem):** nieistniejący adres API zwraca 500 zamiast 404 – `ApiExceptionHandler` łapie `NoResourceFoundException` w ogólnym `Exception`. |
| 2026-12-09 | P0-6 (branch `callBACK-p0-6-model-zdarzenia`): model zdarzenia według READAI §6. Endpoint `POST /api/v1/ingestion/events` zastępuje `/messages` (aplikacja mobilna jeszcze go nie używała). `EventType` z flagami „klasyfikowany” / „ma treść”, `IncomingEventCommand`, `IngestionResult`, `EventIngestionService` (idempotencja po `eventId`, także przy dwóch równoczesnych wysyłkach – łapany `DataIntegrityViolationException` z UNIQUE). Kroki potoku pomijają słowa i punktację dla ANSWERED/OUTGOING; Outbox tylko dla zdarzeń z priorytetem; payload z `eventId` i `type`, bez nadawcy i treści. `SanitizationStep` obcina treść do 2000 znaków. Migracja V7: `event_id`, `event_type` (CHECK), `occurred_at`, `priority_score`, `UNIQUE (recipient_user_id, event_id)`, treść i priorytet mogą być NULL. Testy: 62. Na PostgreSQL: V7 na bazie z istniejącym SMS-em, pełna ścieżka z RabbitMQ (SMS → CRITICAL, powtórka → DUPLICATE, odebrane → bez pusha, numer zastrzeżony → LOW). Kolejna wolna migracja: V8. |
| 2026-12-09 | P0-3 (branch `callBACK-p0-3-odbiorca-z-tokena`): odbiorca zdarzenia z tokena. `IngestionController` ustala użytkownika z `Principal` (e-mail z JWT), `MessageIngestionPipeline.execute(recipientUserId, command)`, z `IncomingMessageCommand` usunięte `recipientUserId` (Spring Boot ignoruje nieznane pola, więc stary klient nie dostaje błędu, ale nie może już wskazać odbiorcy). `IngestionControllerTest` (3 testy przez MockMvc z filtrami bezpieczeństwa i prawdziwym JWT). Testy: 53. Na PostgreSQL: token A + `recipientUserId` B w JSON-ie → wiadomość u A, B ma 0; bez tokena → 403. Sekcja 3 w API.md. |
| 2026-12-09 | Poprawka po scaleniu PR #9 (RabbitMQ), branch `callBACK-rabbitmq-jackson3`: `main` się nie kompilował – kod RabbitMQ był pod Jacksona 2 (`com.fasterxml.jackson.databind`, `Jackson2JsonMessageConverter`), a Spring Boot 4 ma Jacksona 3 (`tools.jackson.databind`, `JacksonJsonMessageConverter`). Konwerter z `setAlwaysConvertToInferredType(true)` (konsument odrzucał `ObjectNode` spoza zaufanych pakietów). `default-requeue-rejected=false` – wiadomość z błędem idzie do DLQ zamiast wracać w pętli (było 813 prób w kilka sekund). W testach listenery RabbitMQ nie startują (`auto-startup=false`). Testy: 50; sprawdzona pełna ścieżka do FCM dry-run na PostgreSQL i RabbitMQ. |
| 2026-12-09 | Poprawka po scaleniu PR #6 (potok) i #7 (P0-5), branch `callBACK-boot4-po-scaleniu`: `main` się nie kompilował – przeniesienie potoku obniżyło Spring Boot do 3.3.5, a P0-5 dodał `spring-boot-starter-flyway`, którego w Boot 3 nie ma. Powrót do Spring Boot 4.1.1 (startery `webmvc` i testowe Boot 4). `ContactLookupStep` szuka nadawcy przez `ContactMatcher` (E.164), test `ContactLookupStepTest`. Testy: 50; aplikacja z potokiem startuje na PostgreSQL 15 z migracjami V1–V6. P0-3 odblokowane. |
| 2026-12-09 | P0-5 (branch `callBACK-p0-5-numery-e164`): numery w E.164 (libphonenumber 9.0.44, domyślny region PL) w kontaktach, rejestracji i profilu; `ContactMatcher` do dopasowania nadawcy; `InvalidFieldException` → błąd pod polem `phoneNumber`; duplikat numeru sprawdzany też przy edycji; migracja V5 w Javie (normalizacja, scalanie duplikatów: zostaje najmocniejsza rola, przy remisie najstarszy) i V6 (`UNIQUE`). **Naprawiony błąd:** w Spring Boot 4 Flyway nie startował z samym `flyway-core` – migracje nigdy nie uruchamiały się przy `bootRun`; teraz `spring-boot-starter-flyway`. Migracje V1–V6 sprawdzone na PostgreSQL 15 na osobnej bazie testowej z danymi w różnych formatach. Testy: 48. Kolejna wolna migracja: V7. |
| 2026-12-07 | Nowy wygląd aplikacji (branch `callBACK-mobile-styl-fiolet-zloto`): tło royal purple, biały tekst, akcent sun gold, bez cieni i gradientów; poziomy jako skala jasności zamiast tęczy, odznaki bez kropek; font Bricolage Grotesque wbudowany przez `expo-font`; w panelu numer telefonu zamiast maila (karta „Podaj swój numer” dla starych kont), strzałki zamiast napisów przy sekcjach, rotujące podpowiedzi „Jak to działa”; rejestracja z numerem; nowe ikony. Opis w `docs/FRONTEND.md`, decyzje w notatkach §2.11. |
| 2026-12-07 | Numer telefonu konta (branch `callBACK-numer-telefonu-konta`): pole `phoneNumber` w rejestracji (wymagane, ta sama walidacja co w kontaktach), migracja V4 `users.phone_number` (NULL dla starych kont), `GET` / `PUT /api/v1/users/me`, `UserProfileServiceImplTest` (4 testy, razem 25). Powód: aplikacja pokazuje u góry numer zamiast maila. Kolejna wolna migracja: V5. |
| 2026-12-07 | Wstępny frontend (branch `callBACK-mobile-wstepny-frontend`): F2–F4 zrobione. Logowanie i rejestracja, konfiguracja kontaktów → słów alarmowych przy pierwszym uruchomieniu, panel, zakładki. Paleta papier / butelkowa zieleń / terakota, typografia szeryf + monospace, bez ikon. Logo i ikona aplikacji „cB”. Nowe zależności: `expo-secure-store`, `react-native-safe-area-context`. Opis w `docs/FRONTEND.md`. **Wstawka frontendowa zakończona – następny krok: punkt powrotu do backendu (etap 2, P0-3).** |
| 2026-12-07 | Backend pod frontend (branch `callBACK-api-pod-frontend`): poziomy słów kluczowych MEDIUM / HIGH / HIGHEST = 25 / 40 / 55 zamiast wagi 1–5 (`KeywordLevel`, migracja V3 z CHECK), w punktacji liczy się tylko najsilniejsze słowo (część P0-7), `ApiExceptionHandler` zwraca `{message, fields}` z kodem 400 zamiast 500/403 (część P1-7), `KeywordMatchStrategyTest` (5 testów). Kolejna wolna migracja: V4 (E.164 / UNIQUE / model zdarzenia). |
| 2026-12-05 | F1 zrobione (branch `callBACK-role-kontaktow`): role NONE–CRITICAL, punkty 0/10/25/50/80 z konfiguracji, migracja V2 (FAMILY→HIGH, MANAGEMENT/CLIENT→MEDIUM, STANDARD→LOW, CHECK na wartości), `ContactRoleStrategyTest` (8 testów). Zaktualizowane README, API.md, ARCHITEKTURA.md, READAI §7.2. Do sprawdzenia: migracja na PostgreSQL. |
| 2026-12-05 | Nowy dokument `docs/NOTATKI-IMPLEMENTACYJNE.md` (materiał do pracy): problemy z testu na telefonie, środowiska i wymagań, decyzje projektowe, ważne fragmenty kodu. Uzupełniany przy każdym zadaniu. |
| 2026-12-05 | F0 / etap 0 zrobione: usunięto zagnieżdżone repo `mobile/.git` (jeden commit startowy create-expo-app, bez zdalnego repo), `mobile/` śledzone w głównym repo razem z prototypem `callback-sensors` i wynikami testu w `SPIKE.md`. |
| 2026-12-05 | Decyzja: wstępny frontend przed resztą backendu (sekcja 3.1, kroki F0–F4). Punkt powrotu do backendu: etap 2, P0-3, po scaleniu branchy z potokiem i RabbitMQ. `mobile/` będzie częścią głównego repo (etap 0 = F0). |
| 2026-12-05 | P0-4 zrobione (branch `callBACK-p0-4-sekret-jwt`): sekret JWT tylko z `JWT_SECRET`, walidacja długości przy starcie, `UTF_8`, wąski `catch` w `isTokenValid`, `JwtServiceTest` (7 testów). Instrukcja w README §1.5. Nowa zasada: jedno zadanie = jeden branch + PR. |
| 2026-11-30 | Test prototypu na Redmi Note 7 (Android 10, MIUI), wyniki w `SPIKE.md`. SMS: źródło A działa na wierzchu i w tle; przy zamkniętej aplikacji bez Autostartu SMS przepada. Połączenia: B daje stan bez numeru, C daje numer i działa nawet przy zabitym procesie. Zmieniono P0-1 i P0-2; dodano P1-14 (SMS-y operatora) i P1-15 (ekran kontroli ustawień). Do pakietu `mobile` doszły `typescript` i `@types/react` (wymagane przez Metro). |
| 2026-11-30 | Decyzje: polskie znaki w słowach kluczowych są ignorowane (READAI §7.3, P0-8); rola NONE tymczasowo = 0 pkt, słowa kluczowe działają (READAI §7.2, do powrotu w §13.1, P0-7). |
| 2026-11-30 | Decyzja: lokalny alarm bez internetu dla kontaktów CRITICAL (READAI §8.6). Zadanie przeniesione z P2-11 do P1-13. |
| 2026-11-30 | READAI: wpisano odpowiedzi na pytania (role NONE–CRITICAL i nowa kalibracja punktów, „Nie” przy SMS-ie, połączenia wychodzące, interwały jako parametry). Otwarte: polskie znaki, znaczenie NONE, lokalny alarm bez internetu. Zaktualizowano P0-7 i P1-2. |
| 2026-11-30 | Nowa struktura roadmapy (zrobione / do zrobienia z priorytetami / kolejność). Dodano READAI.md. Dokumenty pomocnicze przeniesione do `docs/`. |
| 2026-11-30 | Prototyp modułu natywnego Android (`mobile/modules/callback-sensors`) – kompiluje się do APK; test na telefonie czeka na kartę SIM. |
| 2026-11-29 | Przegląd kodu backendu (`docs/przeglad-kodu-2026-11-29.md`). |
