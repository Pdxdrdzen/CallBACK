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
| `RABBITMQ_PORT` | port brokera na tym komputerze, domyślnie 5672 |
| `JWT_SECRET` | podpisywanie tokenów, co najmniej 32 znaki; bez niego backend nie wystartuje |

Plik `.env` czyta `docker compose` i backend. Baza i broker zapamiętują hasła przy pierwszym uruchomieniu, więc późniejsza zmiana w `.env` nie zmieni ich w istniejących wolumenach.

### 3. Serwer w Dockerze

```bash
docker compose up -d --build
docker compose ps
```

Ta komenda buduje i uruchamia cały serwer. Backend czeka, aż baza i broker będą gotowe, a potem Flyway sam wykonuje brakujące migracje.

| Usługa | Adres |
|---|---|
| Backend | <http://localhost:8080> |
| PostgreSQL | `127.0.0.1:5432`, baza `callback_db` |
| RabbitMQ | `127.0.0.1:5672` (inny port: `RABBITMQ_PORT` w `.env`) |
| Panel RabbitMQ | <http://localhost:15672> |

Porty są otwarte tylko dla tego komputera. Stan backendu sprawdza `GET /actuator/health/liveness`.

Kod SMS do rejestracji jest symulowany i widać go w logu:

```bash
docker compose logs backend
```

### 4. Backend bez kontenera (praca nad kodem)

```bash
docker compose stop backend
docker compose up -d db rabbitmq
cd backend
./gradlew bootRun
```

Zatrzymanie kontenera zwalnia port 8080. Zupełnie bez Dockera: `./gradlew bootTestRun` uruchamia backend z bazą H2 w pamięci. Dane znikają po zatrzymaniu, a wiadomości nie trafiają do brokera.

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
./gradlew integrationTest
```

`test` działa bez Dockera (baza H2). `integrationTest` sam uruchamia na czas testów PostgreSQL i RabbitMQ w osobnych kontenerach, więc nie rusza Twojej bazy; trwa około minuty.

### 7. Typowe problemy

- **`ACCESS_REFUSED` z RabbitMQ albo zajęty port 5672:** na Windowsie może działać osobna usługa „RabbitMQ”. Ustaw w `.env` inny port, np. `RABBITMQ_PORT=5674` (notatki §1.17 i §1.28).
- **Backend nie startuje bez `JWT_SECRET`:** to celowe, domyślnego sekretu nie ma.
