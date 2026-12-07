# CallBACK – przegląd kodu (stan na 29.11.2026)

Nov 29, 2026 · @PDrdzen

Zakres przeglądu: cały backend (44 klasy), migracja `V1__init_schema.sql`, `build.gradle`, `docker-compose.yml`, testy i stan aplikacji mobilnej. Kryteria: zgodność z roadmapą i tematem pracy, podatności, bezpieczeństwo, czytelność. Docelowe minimum: obsługa SMS-ów, wiadomości zagrożeniowych i połączeń telefonicznych.

## Ocena ogólna

Fundament jest dobry. Łańcuch przetwarzania z krokami sortowanymi po kolejności, strategie punktacji, Outbox z `SKIP LOCKED`, Flyway z `validate` i sprawdzanie właściciela rekordu przy kontaktach i słowach kluczowych to dobre decyzje, które dobrze się opisze w pracy. Kod jest krótki i łatwo go czytać.

Są jednak trzy rzeczy, które trzeba rozwiązać przed dalszym kodowaniem, bo dotyczą samego pomysłu, a nie stylu:

1. **Źródło danych na telefonie jest pod znakiem zapytania.** W repo nie ma niczego, co odbiera SMS-y, połączenia czy alerty. Mobile to wciąż szablon Expo.
2. **Numery telefonów nigdy się nie dopasują**, więc priorytet według roli kontaktu w praktyce nie działa.
3. **Każdy zalogowany użytkownik może wstrzyknąć wiadomość dowolnej innej osobie.**

## 1. Zgodność z tematem pracy i z minimum

> **Korekta (2026-11-30):** fragmenty o alertach RCB wynikały z błędnego odczytania założeń. „Wiadomość zagrożeniowa” to SMS ze słowem alarmowym, a nie alert z sieci komórkowej. Z kolei „czas od ostatniej interakcji” oznacza brak reakcji na konkretne zdarzenie, a nie „nie rozmawialiście od N dni”. Aktualne założenia są w [READAI.md](../READAI.md), a zadania w [ROADMAP.md](../ROADMAP.md).

**Alerty zagrożeniowe (RCB) prawdopodobnie odpadają w tej formie.** Alerty z sieci komórkowej obsługuje systemowa aplikacja CellBroadcastReceiver. Od Androida 11 pełny dostęp do historii alertów daje uprawnienie podpisu dostępne tylko dla pakietów modułu CellBroadcast. Zwykła aplikacja nie odczyta treści alertu bezpośrednio. Realna opcja to `NotificationListenerService`, czyli czytanie powiadomień wyświetlanych przez systemową aplikację. Trzeba to sprawdzić na własnym telefonie i opisać w pracy jako ograniczenie platformy.

**SMS i połączenia: technicznie da się, ale z zastrzeżeniami.**

- Google Play pozwala prosić o uprawnienia SMS i rejestru połączeń tylko aplikacjom ustawionym jako domyślna aplikacja do SMS, połączeń albo asystent. Na liście zakazanych zastosowań jest wprost ulepszanie powiadomień i alertów SMS lub połączeń, czyli dokładnie CallBACK. Dla pracy inżynierskiej instalowanej poza sklepem to nie blokuje, ale warto to opisać w analizie problemu.
- Warto rozważyć `NotificationListenerService` dla SMS-ów i `CallScreeningService` dla połączeń przychodzących, bo nie wymagają roli domyślnej aplikacji.
- Na iOS nie da się tego zrobić wcale. Warto już teraz zapisać, że część kliencka to Android.
- Expo Go tego nie uruchomi. Potrzebny jest development build z natywnym modułem w Kotlinie. To spory kawałek pracy, którego nie ma w roadmapie.

**Model danych nie zna typu zdarzenia.** `IncomingMessageCommand` ma tylko nadawcę i treść, bez pola SMS / CALL / EMERGENCY\_ALERT. Połączenie nie ma treści, a `rawContent` jest `@NotBlank`, więc połączenia nie da się nawet przesłać.

**Brakuje części tematu pracy, a roadmapa jej nie przewiduje.** Temat mówi o monitorowaniu czasu od ostatniej interakcji z wybranymi osobami i przypomnieniach o kontakcie. Roadmapa (krok 4.3) ma SLA dla pojedynczej wiadomości („oddzwoń w 15 minut”). To inna funkcja. Brakuje „nie rozmawiałeś z mamą od 14 dni”, czyli `last_interaction_at` i interwału przypomnień na kontakcie.

**Pytanie o architekturę, na które praca powinna odpowiadać.** SMS przychodzi na telefon, idzie na serwer, przez RabbitMQ i FCM, i wraca na ten sam telefon. Bez internetu wiadomość alarmowa nie dostanie priorytetu, a do tego dochodzi opóźnienie. Serwer ma sens przy monitoringu, historii, wielu urządzeniach i wymaganych w temacie kolejkach, ale w rozdziale projektowym warto to wprost uzasadnić. Warto też rozważyć lokalną klasyfikację awaryjną na telefonie.

## 2. Bezpieczeństwo

### Krytyczne

- **Wstrzykiwanie wiadomości innym użytkownikom.** `IngestionController` przyjmuje `recipientUserId` z treści żądania. Każdy z ważnym tokenem może wysłać wiadomość z dowolnym nadawcą i treścią do dowolnego użytkownika. Skoro źródłem jest telefon właściciela, odbiorca powinien pochodzić z tokena, a nie z JSON-a.
- **Domyślny sekret JWT wpisany w kod** (`@Value(...:bardzo_dlugi_i_bezpieczny_klucz...)`). Jeśli zmienna środowiskowa nie jest ustawiona, aplikacja startuje po cichu z sekretem z publicznego repozytorium i każdy może podrobić token. Dodatkowo `getBytes()` jest bez kodowania znaków.

### Ważne

- **Brak limitu prób logowania.** Bucket4j nie jest nawet w zależnościach, choć roadmapa go wymaga.
- **Atak czasowy przy logowaniu.** Dla nieistniejącego e-maila BCrypt się nie wykonuje, więc odpowiedź jest dużo szybsza. Po czasie odpowiedzi da się sprawdzić, które konta istnieją. Roadmapa wprost wymienia ochronę przed tym atakiem.
- **Brak globalnej obsługi wyjątków.** `IllegalArgumentException` („kontakt już istnieje”, „nie znaleziono”) kończy się kodem 500 zamiast 400/404/409.
- **Token ważny 24 godziny, bez refresh tokena.** Roadmapa ma rotację refresh tokenów, a `AuthResponse` ich nie zawiera. Token działa też po usunięciu konta, bo filtr nie sprawdza, czy użytkownik istnieje.
- **Prywatność treści SMS-ów (RODO).** Pełna treść trafia do bazy dwa razy (`raw_content` i `sanitized_content`), do logów (`FCM DRY-RUN ... treść='{}'`) i docelowo do Google przez FCM. Lepiej wysyłać push zawierający tylko `messageId` i pobierać treść w aplikacji.
- **Dane dostępowe jawnym tekstem** w `application.properties`, `build.gradle`, `docker-compose.yml` i README. Porty 5432, 5672 i 15672 są wystawione na wszystkie interfejsy.

### Drobne

- `show-sql=true` i Flyway na poziomie DEBUG.
- Sanityzacja to jedno wyrażenie `<[^>]*>`. W SMS-ach wyświetlanych przez React Native `<Text>` i tak nie ma ryzyka XSS. Bardziej liczy się kodowanie przy wyświetlaniu niż obcinanie wejścia.
- E-maile nie są normalizowane do małych liter, więc `Jan@x.pl` i `jan@x.pl` to dwa różne konta.

## 3. Błędy w logice

- **Dopasowanie numerów (najważniejsze).** Kontakt jest zapisany jako `+48 123 456 789`, a SMS przyjdzie od `+48123456789`. `findByUserIdAndPhoneNumber` porównuje dokładnie, więc prawie każdy nadawca będzie „nieznany” i dostanie 5 punktów. Numery trzeba normalizować do E.164 przy zapisie i przy wyszukiwaniu (np. libphonenumber). W bazie nie ma też ograniczenia `UNIQUE (user_id, phone_number)`, tylko zwykły indeks.
- **Konsument RabbitMQ zapętli się zamiast trafić do DLQ.** Przy domyślnych ustawieniach wyjątek z `FcmNotificationService` odsyła wiadomość z powrotem do kolejki w nieskończoność. Brakuje retry z backoffem albo `default-requeue-rejected=false`.
- **Payload w Outboxie nie zawiera nadawcy ani treści**, a konsument ich szuka. Push zawsze będzie miał tytuł „Nieznany” i pustą treść. JSON jest sklejany przez `String.format` zamiast `ObjectMapper`.
- **Publisher czeka do 5 s na potwierdzenie każdej wiadomości wewnątrz transakcji z blokadą.** Przy 50 zdarzeniach to do 250 s z trzymanymi blokadami. `mandatory=true` bez `ReturnsCallback` oznacza, że wiadomość bez trasy zostanie oznaczona jako przetworzona.
- **Słowa kluczowe dopasowuje `contains`.** „pilne” pasuje do „niepilne”, a „wypadek” nie znajdzie „wypadku”. `toLowerCase()` jest bez `Locale`.
- **Punktacja daje się nadużyć.** Nieznany numer (5) z „pilne” o wadze 5 (50) daje 55 punktów, czyli HIGH. Spam z jednym słowem przebija wiadomość od rodziny bez słów kluczowych (45).

## 4. Rozjazdy: dokumentacja, roadmapa, baza i kod

| Element | Dokumentacja / roadmapa | Kod | Baza |
| --- | --- | --- | --- |
| Rola VIP | jest | brak w enumie (przykład z dokumentacji zwróci 400) | – |
| Imię kontaktu | max 150 | max 30 | 150 |
| Telefon | max 30 | max 15 | 30 |
| Pole słowa kluczowego | `word` | `keyword` | `keyword` (100) |
| Waga | 1–5 (dok.), 1–100 (roadmapa) | 1–5 | 1–100 |
| `is_regex`, `is_active` | są | brak w encji | są |
| Endpointy słów kluczowych | `POST/GET /keywords` | `/keywords/create`, `/keywords/get` | – |
| `userId` z `@AuthenticationPrincipal` | tak | e-mail z `Principal` (dodatkowe zapytanie przy każdym żądaniu) | – |

Kolejność prac też odbiega od roadmapy. Bieżąca gałąź to `callBACK-rabbtmq-config` z niezacommitowaną fazą 4, a brakuje jeszcze:

- krok 1.3: rate limiting, `InputSanitizer`, nagłówki bezpieczeństwa (są zakomentowane),
- krok 1.4: refresh tokeny,
- krok 2.2: przełączanie słów kluczowych,
- krok 2.3: reguły powiadomień w całości,
- faza 3: `TimeWindowStrategy`.

## 5. Czytelność i architektura

- **Architektura nazywa się „Clean/Hexagonal”, ale nią nie jest.** `MessageProcessingContext` w warstwie aplikacji trzyma encje JPA, serwisy używają repozytoriów JPA bezpośrednio, a `domain/repository` jest pusty. Uczciwie byłoby nazwać to w pracy architekturą warstwową zamiast przerabiać wszystko na porty i adaptery.
- `UserPrincipal` istnieje, ale nikt go nie używa. W `SecurityConfig` jest blok zakomentowanego kodu, a w kodzie zostały komentarze w stylu `// <--- Tutaj była luka`.
- Pliki mają mieszane końce linii (CRLF i LF).
- **Testy:** jest tylko `contextLoads()`, i to na H2 zamiast Testcontainers. Kolumna `JSONB` i `create-drop` na H2 to typowe źródło problemów. Temat wymaga testów poprawności klasyfikacji, a strategie i kroki potoku to czyste klasy, łatwe do testów jednostkowych.
- Backend nie ma `Dockerfile` ani usługi w `docker-compose.yml`, a temat zapowiada testy wydajności środowiska Docker Compose.

## Priorytety poprawek

- [ ] Sprawdzić na własnym telefonie (Android, development build), co da się realnie odebrać: SMS, połączenia i alerty przez `NotificationListenerService`. Od tego zależy kształt `IncomingMessageCommand`.
- [ ] Brać odbiorcę z tokena w endpointcie przyjmowania wiadomości i usunąć domyślny sekret JWT.
- [ ] Normalizować numery do E.164 i dodać ograniczenie unikalności w bazie.
- [ ] Dodać typ zdarzenia (SMS / CALL / ALERT) i funkcję „ostatniej interakcji” z kontaktem, której wymaga temat.
- [ ] Ujednolicić dokumentację, DTO i schemat bazy, dodać globalną obsługę wyjątków.
- [ ] Dokończyć rate limiting i refresh tokeny, a potem wrócić do RabbitMQ i FCM (retry, DLQ, payload).

## Źródła

- [Android Open Source Project – CellBroadcast module](https://source.android.com/docs/core/ota/modular-system/cellbroadcast)
- [Google Play – SMS and Call Log permissions](https://support.google.com/googleplay/android-developer/answer/9047303)
- [Google Play – SMS and Call Log Permissions policy](https://support.google.com/googleplay/android-developer/answer/16909972)
