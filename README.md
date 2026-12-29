# CallBACK - System Priorytetyzacji i Triage Powiadomień

CallBACK to system inteligentnej segregacji (triage) wiadomości przychodzących, klasyfikacji priorytetów oraz niezawodnego dostarczania powiadomień Push (FCM) z omijaniem trybu wyciszenia (DND) dla zdarzeń o statusie krytycznym oraz pilnowaniem SLA kontaktu zwrotnego.

## Dokumentacja

| Plik | Zawartość |
|---|---|
| [READAI.md](READAI.md) | jak system ma działać: problem, scenariusze, priorytety, przypomnienia, przypadki skrajne |
| [ROADMAP.md](ROADMAP.md) | stan projektu: co zrobione, co do zrobienia (priorytety), kolejność, dziennik zmian |
| [docs/FRONTEND.md](docs/FRONTEND.md) | aplikacja mobilna: ekrany, przepływ, wygląd, uruchomienie, znane braki |
| [docs/NOTATKI-IMPLEMENTACYJNE.md](docs/NOTATKI-IMPLEMENTACYJNE.md) | problemy i rozwiązania, decyzje projektowe, ważne fragmenty kodu – materiał do pracy inżynierskiej |
| [docs/API.md](docs/API.md) | endpointy REST i przykładowe żądania |
| [docs/ARCHITEKTURA.md](docs/ARCHITEKTURA.md) | opis pakietów i klas backendu |
| [docs/przeglad-kodu-2026-11-29.md](docs/przeglad-kodu-2026-11-29.md) | przegląd kodu: bezpieczeństwo, błędy logiki, rozbieżności |
| [mobile/modules/callback-sensors/SPIKE.md](mobile/modules/callback-sensors/SPIKE.md) | prototyp odbioru SMS-ów i połączeń na Androidzie, instrukcja testu |

## Uruchomienie

### 1. Czego potrzebujesz

- Docker Desktop (PostgreSQL 15 i RabbitMQ 3 działają w kontenerach),
- JDK 17 lub 21,
- Node.js i Android SDK (tylko do aplikacji mobilnej),
- telefon z Androidem i włączonym debugowaniem USB albo emulator.

### 2. Dane dostępowe

Hasła i sekret JWT nie są w repozytorium. Skopiuj wzór i wpisz własne wartości:

```bash
cp .env.example .env
```

| Zmienna | Do czego |
|---|---|
| `DB_USER`, `DB_PASSWORD` | baza `callback_db` |
| `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD` | broker i jego panel |
| `JWT_SECRET` | podpisywanie tokenów, co najmniej 32 znaki; bez niego backend nie wystartuje |

Plik `.env` czyta `docker compose` i backend. Baza i broker zapamiętują hasła przy pierwszym uruchomieniu, więc późniejsza zmiana w `.env` nie zmieni ich w istniejących wolumenach.

### 3. Baza i broker

```bash
docker compose up -d db rabbitmq
docker compose ps
```

| Usługa | Adres |
|---|---|
| PostgreSQL | `127.0.0.1:5432`, baza `callback_db` |
| RabbitMQ | `127.0.0.1:5672` |
| Panel RabbitMQ | <http://localhost:15672> |

Porty są otwarte tylko dla tego komputera.

### 4. Backend

```bash
cd backend
./gradlew bootRun
```

Backend działa na <http://localhost:8080>. Przy starcie Flyway sam wykonuje brakujące migracje z `backend/src/main/resources/db/migration`, a Hibernate tylko sprawdza zgodność tabel z encjami.

Kod SMS do rejestracji jest symulowany: szukaj w logu backendu linii „SMS (symulacja”.

Bez Dockera: `./gradlew bootTestRun` uruchamia backend z bazą H2 w pamięci. Dane znikają po zatrzymaniu, a wiadomości nie trafiają do brokera.

### 5. Aplikacja mobilna

```powershell
cd mobile
npm install
npx expo run:android
```

Przy telefonie podłączonym przez USB przekieruj porty, żeby aplikacja widziała backend i Metro:

```powershell
adb reverse tcp:8080 tcp:8080
adb reverse tcp:8081 tcp:8081
```

Gdy APK jest już zainstalowane, wystarczy `npx expo start`. Więcej, także o błędzie „Filename longer than 260 characters”: [docs/FRONTEND.md](docs/FRONTEND.md).

### 6. Testy

```bash
cd backend
./gradlew test
```

### 7. Typowe problemy

- **`ACCESS_REFUSED` z RabbitMQ, choć hasło jest dobre:** na Windowsie może działać osobna usługa „RabbitMQ”, która zajęła port 5672 przed kontenerem. Zatrzymaj ją i uruchom backend ponownie (notatki §1.17).
- **Backend nie startuje bez `JWT_SECRET`:** to celowe, domyślnego sekretu nie ma.
