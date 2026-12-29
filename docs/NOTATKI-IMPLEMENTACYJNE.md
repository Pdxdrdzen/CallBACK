# Notatki implementacyjne – materiał do pracy inżynierskiej

Zbiór rzeczy, które warto opisać w pracy: napotkane problemy i ich rozwiązania, decyzje projektowe z uzasadnieniem, najważniejsze fragmenty kodu. Dopisywane na bieżąco, najnowsze na górze w każdej sekcji.

Różnica względem innych dokumentów:
- [READAI.md](../READAI.md) – **jak system ma działać** (wymagania),
- [ROADMAP.md](../ROADMAP.md) – **co zrobione i co dalej** (stan),
- ten plik – **co po drodze było trudne, dlaczego coś zrobiono tak, a nie inaczej** (materiał do rozdziałów o implementacji, problemach i weryfikacji).

Format wpisu: *Kontekst → Problem → Rozwiązanie → Do pracy* (sugerowany rozdział lub sposób użycia).

---

## 1. Problemy i rozwiązania

### 1.28. Kontener RabbitMQ nie startował: port 5672 zajęty (2026-12-29, P2-9)

- **Objaw:** `docker compose up` kończyło się błędem „ports are not available … 127.0.0.1:5672”.
- **Przyczyna:** ta sama usługa Windows „RabbitMQ” co w §1.17, która startuje razem z systemem. Wcześniej port był otwarty na wszystkich adresach i oba programy działały obok siebie, a backend trafiał do niewłaściwego.
- **Rozwiązanie:** port po stronie komputera jest ustawiany zmienną `RABBITMQ_PORT` (domyślnie 5672), czytaną przez `docker-compose.yml` i `application.properties`. Backend w kontenerze łączy się wewnętrzną siecią Dockera (`rabbitmq:5672`), więc kolizja go nie dotyczy.

### 1.27. Otwarty ekran Start nie pokazywał nowego przypomnienia (2026-12-29)

- **Objaw:** po nieodebranym połączeniu powiadomienie systemowe się pojawiało, ale otwarty ekran Start był bez zmian do ręcznego odświeżenia.
- **Przyczyna:** lista przypomnień była pobierana tylko przy starcie aplikacji, powrocie do niej i przeciągnięciu w dół. Zdarzenie wysyła moduł natywny, więc część w JavaScripcie nie wiedziała, że na serwerze coś się zmieniło.
- **Rozwiązanie:** aplikacja pobiera przypomnienia 3 s po zdarzeniu z telefonu oraz co 15 s, gdy jest na pierwszym planie. Drugi sposób obejmuje też odpowiedź udzieloną z powiadomienia i wolniejszą wysyłkę. Błąd tego odświeżania nie jest pokazywany, bo następna próba jest za chwilę.

### 1.26. Pusty ekran aplikacji: Metro słuchało tylko na IPv6 (2026-12-22, P1-16)

- **Objaw:** telefon po USB pokazywał pusty ekran, a w logu był błąd `Couldn't connect to "ws://localhost:8081/…"`, choć Metro odpowiadało w przeglądarce.
- **Przyczyna:** `expo start --localhost` nasłuchiwało tylko na `[::1]:8081`, a `adb reverse` łączy się z `127.0.0.1`.
- **Rozwiązanie:** zmienna `NODE_OPTIONS=--dns-result-order=ipv4first` przed startem Metro.

### 1.25. Emulator: brak miejsca i brak biblioteki `libreactnative.so` (2026-12-22, P1-16)

- **Objaw 1:** gotowy emulator nie startował: „Not enough space to create userdata partition” (12 GB, a na C: było 7,5 GB). **Rozwiązanie:** tymczasowy emulator na innym dysku (`ANDROID_AVD_HOME`, `disk.dataPartition.size=6G`), usunięty po testach.
- **Objaw 2:** aplikacja zamykała się od razu z `SoLoaderDSONotFoundError: libreactnative.so`. **Przyczyna:** APK dla telefonu (`arm64-v8a`) da się zainstalować na emulatorze x86_64, ale React Native szuka bibliotek w `lib/x86_64`. **Rozwiązanie:** budowanie z `-PreactNativeArchitectures=arm64-v8a,x86_64`.
- **Objaw 3:** po `expo prebuild` (z ustawionym `CI=1`) build przestał działać, a Metro przestało odpowiadać. **Przyczyna:** prebuild utworzył folder `android/` od nowa. **Rozwiązanie:** po każdym prebuild ponownie `generateCodegenArtifactsFromSchema` i restart Metro.

### 1.24. Docker Desktop nie startuje – stary plik gniazda `dockerInference` (2026-12-19, P2-6)

- **Objaw:** Docker Desktop 4.67 zamyka się zaraz po starcie z komunikatem „unexpected error”; `docker` nie łączy się z silnikiem, a dystrybucja WSL `docker-desktop` pozostaje zatrzymana.
- **Przyczyna (z logu `%LOCALAPPDATA%\Docker\log\host\com.docker.backend.exe.log`):** „initializing Inference manager: listening on …\Docker\run\dockerInference: … The file cannot be accessed by the system”. W katalogu `run` został plik gniazda (reparse point) z 16.12.2026 po wcześniejszym, nieczystym zamknięciu Dockera, a nowy start nie potrafi go zastąpić.
- **Rozwiązanie:** po stronie użytkownika – zamknąć Docker Desktop, skasować ten plik (albo zrestartować komputer) i uruchomić Dockera ponownie. Nie dotyczy kodu projektu; wpis zostawiony, bo blokuje uruchomienie bazy i brokera.

### 1.23. Wylogowanie po instalacji nowej wersji – zgubiony refresh token (2026-12-13, P1-11)

- **Kontekst:** instalacja nowej wersji aplikacji (`adb install -r`) w chwili, gdy telefon po wybudzeniu odświeżał access token.
- **Problem:** serwer wydał nowy refresh token i oznaczył stary jako zużyty, ale instalacja zabiła proces, zanim telefon zapisał nowy. Po starcie telefon użył starego tokenu – serwer uznał to za kradzież (ponowne użycie zużytego tokenu, P1-8) i unieważnił całą sesję. W logu: „Ponowne użycie zużytego refresh tokenu … unieważniono 1 tokenów”. Aplikacja pokazała ekran logowania.
- **Rozwiązanie:** na razie brak – to ryzyko opisane w §2.31. Przy zwykłym używaniu zdarza się rzadko (proces musiałby zginąć w ułamku sekundy między odpowiedzią serwera a zapisem), a skutek to ponowne logowanie, nie utrata danych. Możliwa poprawka na później: krótki okres łaski na serwerze (np. 30 s), w którym poprzedni token zwraca ten sam nowy token zamiast unieważniać sesję.
- **Do pracy:** tak – przykład kompromisu między bezpieczeństwem (rotacja tokenów, wykrywanie kradzieży) a wygodą.

Przy teście P1-11 jednorazowo zaobserwowano dwie niechciane zmiany reguły krytycznej (inne dźwięki niż kliknięte) zaraz po kliknięciu „posłuchaj”; po ponownym uruchomieniu zmiana → „Przywróć domyślne” działała poprawnie i nie udało się tego powtórzyć – najpewniej stuknięcia z `adb` trafiły w przesunięty ekran.

### 1.22. Telefon pytał serwer o przypomnienie kilka razy w ciągu pół sekundy (2026-12-13, P1-12)

- **Kontekst:** test powtórnego przypomnienia przy zablokowanym ekranie.
- **Problem:** telefon planował kolejne pobranie na `nextReminderAt` + 10 s. Gdy serwer jeszcze nie wysłał przypomnienia (monitor działa co pewien czas), odpowiedź zawierała ten sam, już miniony `nextReminderAt`, więc opóźnienie wychodziło ujemne i pobranie ruszało od razu – trzy razy w 0,4 s.
- **Rozwiązanie:** najkrótsza przerwa między pobraniami to 30 s (`MIN_DELAY_MS`).
- **Do pracy:** tak – przykład, że telefon nie może zakładać, że serwer zrobi coś dokładnie o czasie.

Przy okazji znów wrócił problem z §1.21: Metro nie zauważył ani nowego pliku, ani zmiany w istniejącym. Restart z `--clear` pomógł. Backend testowy musiał też ruszyć bez konsumentów RabbitMQ (`spring.rabbitmq.listener.simple.auto-startup=false`), bo port 5672 na IPv4 znów zajął lokalny RabbitMQ z Windows (§1.17) – przypomnienia i przyjmowanie zdarzeń nie korzystają z kolejki.

### 1.21. Metro nie widział nowego pliku (2026-12-12, P1-10)

- **Kontekst:** test P1-10 na telefonie, Metro uruchomiony dużo wcześniej (przed przełączeniem brancha).
- **Problem:** aplikacja pokazywała stary ekran. Paczka JS z Metro zwracała 500 „Unable to resolve module ./config”, choć plik `src/config.js` istniał – obserwator plików Metro na Windows nie zauważył nowego pliku, a aplikacja w trybie debug została przy poprzedniej paczce.
- **Rozwiązanie:** restart Metro z `--clear`. Przy kolejnych testach: po przełączeniu brancha albo dodaniu plików najpierw sprawdzić `http://localhost:8081/index.bundle?platform=android`.
- **Do pracy:** nie – kwestia środowiska.

### 1.20. Testy nagle łączyły się z RabbitMQ (2026-12-12)

- **Objaw:** po dodaniu dwóch klas testowych 7 klas, które wcześniej przechodziły, kończyło się błędem startu kontekstu: `Failed to start bean 'internalRabbitListenerEndpointRegistry'` → `ACCESS_REFUSED`. Testy nie powinny w ogóle łączyć się z brokerem (`spring.rabbitmq.listener.simple.auto-startup=false`).
- **Przyczyna:** Spring Framework 7 wstrzymuje (`stop()`) konteksty testowe z pamięci podręcznej, gdy test przełącza się na inny kontekst, i wznawia je (`start()`) przy ponownym użyciu. `start()` uruchamia wszystkie komponenty cyklu życia – także nasłuchiwacze RabbitMQ z `auto-startup=false`, bo ta flaga dotyczy tylko startu przy tworzeniu kontekstu. Nowe klasy testowe dodały kolejne warianty kontekstu (inne `@MockitoBean`), więc doszło do przełączania. Nasłuchiwacze łączyły się z kontenerem RabbitMQ bez danych logowania (testowy `application.properties` ich nie ma) – stąd odmowa.
- **Rozwiązanie:** `spring.test.context.cache.pause=never` w `src/test/resources/spring.properties`.
- **Wniosek do pracy:** zmiana domyślnego zachowania frameworka po aktualizacji (Spring Boot 4 / Framework 7) ujawniła się dopiero przy większej liczbie kontekstów – błąd zależał od kolejności i liczby klas testowych, a nie od zmienionego kodu.

### 1.19. Monitor przypomnień działał w testach, a na PostgreSQL nie (2026-12-12)

- **Objaw:** wszystkie testy (H2) przechodziły, ale po uruchomieniu na PostgreSQL monitor co 2 s logował „Unexpected error occurred in scheduled task” z `TransactionRequiredException: No active transaction` i nie wysłał żadnego przypomnienia.
- **Przyczyna:** metoda `run()` z `@Scheduled` wywoływała `processDue()` z tej samej klasy. `@Transactional` działa przez proxy Springa, a wywołanie wewnątrz obiektu omija proxy, więc transakcji nie było. Zapytanie z blokadą (`PESSIMISTIC_WRITE`) wymaga transakcji. Testy wywoływały `processDue()` z zewnątrz – przez proxy – więc błędu nie widziały.
- **Rozwiązanie:** `@Transactional` także na `run()` oraz test, który wywołuje `run()`, czyli tę samą ścieżkę co harmonogram.
- **Wniosek do pracy:** testy powinny wchodzić do kodu tą samą drogą co produkcja (tu: metoda harmonogramu, a nie metoda pomocnicza). Uruchomienie na prawdziwej bazie i brokerze wykryło błąd, którego 130 testów nie wykryło – argument za testami integracyjnymi (P2-8, Testcontainers).

### 1.18. Nieistniejący adres API zwracał 500 zamiast 404 (2026-12-12)

- **Objaw:** przy teście P0-8 pomyłka w adresie (`/api/v1/keywords` zamiast `/api/v1/keywords/create`) dała 500 i pełny stos wyjątku w logu jako „Nieobsłużony wyjątek”.
- **Przyczyna:** w Spring Framework 6.1+ brak pasującego kontrolera kończy się wyjątkiem `NoResourceFoundException` (handler zasobów statycznych nie znajduje pliku). `@RestControllerAdvice` miał ogólną metodę `@ExceptionHandler(Exception.class)`, więc przechwytywał go przed domyślną obsługą Springa, która dałaby 404. To samo dotyczyło złej metody HTTP (405) i złego typu treści (415).
- **Rozwiązanie:** osobne metody dla `NoResourceFoundException` → 404, `HttpRequestMethodNotSupportedException` → 405 z nagłówkiem `Allow` i `HttpMediaTypeNotSupportedException` → 415, wszystkie w formacie `{message, fields}`.
- **Wniosek do pracy:** ogólny handler `Exception` jest przydatny jako siatka bezpieczeństwa (klient nie widzi szczegółów błędu), ale przejmuje też wyjątki, które framework sam zamienia na właściwe kody – trzeba je obsłużyć jawnie. Błędne 500 zaśmieca też logi i utrudnia wykrywanie prawdziwych awarii.

### 1.17. `localhost:5672` trafiał do innego RabbitMQ niż kontener (2026-12-12)

- **Objaw:** aplikacja nie startowała – `ACCESS_REFUSED` dla `callback_user`, choć w kontenerze `rabbitmqctl authenticate_user` działał, a w logu brokera nie było żadnej odmowy.
- **Przyczyna:** na Windowsie była zainstalowana i uruchamiana automatycznie usługa „RabbitMQ”. Po restarcie komputera zajęła `0.0.0.0:5672` (IPv4) przed Dockerem, który dostał port tylko na IPv6. Java łączy się z `localhost` po IPv4, więc trafiała do lokalnej usługi bez użytkownika `callback_user`. Brak wpisów w logu kontenera był wskazówką, że połączenie w ogóle do niego nie dociera.
- **Diagnoza:** `Get-NetTCPConnection -LocalPort 5672 -State Listen` pokazał dwa procesy: `erl` (usługa) i `com.docker.backend`.
- **Rozwiązanie:** zatrzymanie lokalnej usługi. Zostaje w trybie automatycznym, więc po restarcie problem może wrócić – wtedy `Set-Service RabbitMQ -StartupType Manual` (wymaga administratora).
- **Wniosek do pracy:** port w `docker-compose.yml` jest wystawiony na wszystkich interfejsach; kolizja z lokalnie zainstalowanym brokerem to typowa pułapka środowiska deweloperskiego, warta wzmianki w instrukcji uruchomienia.

### 1.16. RabbitMQ po przejściu na Spring Boot 4: Jackson 3, zaufane pakiety i pętla ponowień (2026-12-09)

- **Problem 1 – kompilacja:** kod RabbitMQ powstał na Boot 3.3.5 i używał `com.fasterxml.jackson.databind.JsonNode/ObjectMapper` oraz `Jackson2JsonMessageConverter`. Spring Boot 4 dostarcza **Jacksona 3**, który zmienił pakiet na `tools.jackson.databind`; w Spring AMQP 4 konwerter nazywa się `JacksonJsonMessageConverter`. (Adnotacje `com.fasterxml.jackson.annotation` zostały w starym pakiecie.)
- **Problem 2 – test `contextLoads`:** testowe `application.properties` całkowicie zastępuje główne, więc nie ma w nim danych RabbitMQ i listener logował się jako `guest` (odmowa). Rozwiązanie: w testach `spring.rabbitmq.listener.simple.auto-startup=false` – testy nie wymagają działającego brokera.
- **Problem 3 – konsument nie czytał wiadomości:** konwerter zapisuje klasę Javy w nagłówku `__TypeId__` (`ObjectNode`), a po stronie odbiorcy ufa tylko `java.util` i `java.lang`. Rozwiązanie: `setAlwaysConvertToInferredType(true)` – typ bierzemy z parametru metody `@RabbitListener` (`JsonNode`), nie z nagłówka. To też bezpieczniejsze: nadawca nie decyduje, jaką klasę zdeserializujemy.
- **Problem 4 – pętla ponowień:** Spring domyślnie odkłada odrzuconą wiadomość z powrotem do kolejki, więc „zatruta” wiadomość krążyła bez końca (813 prób w kilka sekund, obciążenie CPU), a skonfigurowane DLX/DLQ nie były używane. Rozwiązanie: `spring.rabbitmq.listener.simple.default-requeue-rejected=false` – wiadomość z błędem trafia do `callback.queue.dlq`.
- **Weryfikacja:** test end-to-end na tymczasowej bazie: rejestracja → kontakt CRITICAL `+48 600 100 300` → SMS z „600100300” → 80 pkt, CRITICAL → Outbox → kolejka `callback.queue.critical` → konsument → `FcmNotificationService` (dry-run). Zero błędów listenera, kolejki puste.
- **Wniosek do pracy:** ten sam wzorzec co §1.15 – kod poprawny na swoim branchu (Boot 3) przestaje się kompilować po scaleniu z `main` (Boot 4). Testy jednostkowe nie wykryłyby problemów 3 i 4 – wyszły dopiero w teście z prawdziwym brokerem.

### 1.15. Po scaleniu dwóch poprawnych branchy `main` się nie kompiluje (2026-12-09)

- **Problem:** branch z potokiem i branch P0-5 osobno budowały się i przechodziły testy, ale po scaleniu obu `main` kończył się błędem `Could not find org.springframework.boot:spring-boot-starter-flyway`.
- **Przyczyna:** przy przenoszeniu brancha z potokiem na aktualny `main` w `build.gradle` zmieniono Spring Boot z 4.1.1 na 3.3.5 (i startery na wersje z Boot 3). P0-5 dodał starter Flyway, który istnieje dopiero w Boot 4 (§1.14). Git nie zgłosił konfliktu, bo zmiany dotyczyły różnych linii – konflikt był w znaczeniu, nie w tekście.
- **Rozwiązanie:** powrót do Boot 4.1.1, na którym powstała reszta projektu; kod potoku nie wymagał zmian. Obie możliwości (Boot 3.3.5 + `flyway-core` i Boot 4.1.1 + starter) sprawdzone na kopii `main` – obie przechodziły testy, wybór był decyzją projektową.
- **Wniosek do pracy:** zielone testy na każdym branchu nie gwarantują zielonego `main`. Argument za CI uruchamianym na wyniku scalenia (np. GitHub Actions na PR), a nie tylko lokalnie na branchu.

### 1.14. Flyway w Spring Boot 4 nie uruchamiał migracji (2026-12-09)

- **Problem:** pierwsze uruchomienie aplikacji na pustej bazie PostgreSQL kończyło się `Schema validation: missing table [contacts]`. W logu nie było ani jednej linii Flyway. Wspólna baza deweloperska była na V1 tylko dlatego, że ktoś uruchomił kiedyś ręcznie `gradlew flywayMigrate`.
- **Przyczyna:** w Spring Boot 4 automatyczna konfiguracja Flyway została przeniesiona z `spring-boot-autoconfigure` do osobnego modułu `spring-boot-flyway`. Sama zależność `org.flywaydb:flyway-core` (wystarczająca w Boot 3) już nie uruchamia migracji przy starcie. Testy tego nie wykryły, bo działają na H2 z `ddl-auto=create-drop` i wyłączonym Flyway.
- **Rozwiązanie:** `implementation 'org.springframework.boot:spring-boot-starter-flyway'` zamiast `flyway-core`. Po zmianie migracje V1–V6 przeszły na PostgreSQL 15.
- **Wniosek do pracy:** testy na H2 nie sprawdzają migracji ani zgodności schematu z encjami. Argument za P2-8 (Testcontainers z prawdziwym PostgreSQL).

### 1.13. Build natywny: ścieżka dłuższa niż 260 znaków (2026-12-07)

- **Problem:** po dodaniu `react-native-safe-area-context` build pada w `buildCMakeDebug[arm64-v8a]`: ninja zgłasza „Filename longer than 260 characters” dla plików wygenerowanych przez codegen.
- **Przyczyna:** repozytorium leży głęboko (`C:\Users\…\.gemini\antigravity-ide\scratch\callback-app`), a CMake dokłada do tego długie ścieżki w `app\.cxx`. Windows bez włączonych długich ścieżek ma limit 260 znaków.
- **Rozwiązanie:** podmontować repozytorium jako dysk i budować z krótkiej ścieżki: `subst X: <ścieżka repo>`, usunąć `mobile\android\app\.cxx`, uruchomić `gradlew assembleDebug` z `X:\mobile\android`. Po buildzie `subst X: /d`. **Pułapka:** `npx expo prebuild` trzeba uruchamiać z prawdziwej ścieżki (`C:\…`), a z `X:` tylko Gradle. Prebuild z `X:` kończy się w codegenie błędem „this and base files have different roots”: Node rozwiązuje część ścieżek do `C:\…`, a część zostaje na `X:\…`. Alternatywa na stałe: przenieść repozytorium bliżej korzenia dysku albo włączyć `LongPathsEnabled` w rejestrze (zmiana systemowa, wymaga administratora).

### 1.12. `expo prebuild` nie może usunąć folderu `android/` – EBUSY (2026-12-07)

- **Problem:** po dodaniu natywnej zależności `prebuild --clean` kończy się `EBUSY: resource busy or locked, rmdir …\mobile\android`, a nieudana próba zostawia folder w połowie usunięty – kolejny build pada na CMake.
- **Przyczyna:** na Windowsie katalog blokują procesy, które w nim „siedzą”: demon Gradle, Metro (obserwuje pliki) i nawet powłoka z katalogiem roboczym wewnątrz `android/`.
- **Rozwiązanie:** zatrzymać Metro i demona Gradle (`gradlew --stop`), wyjść z katalogu, potem `npx expo prebuild --platform android --clean`. Folder `android/` jest generowany i nie jest w repozytorium, więc można go odtwarzać bez strat.

### 1.11. Pasek statusu nachodzi na górny pasek aplikacji (2026-12-07)

- **Problem:** Expo SDK 57 włącza tryb edge-to-edge – aplikacja rysuje się pod paskiem statusu i paskiem nawigacji. `StatusBar.currentHeight` nie dało poprawnego odstępu.
- **Rozwiązanie:** `react-native-safe-area-context` (`SafeAreaProvider` + `useSafeAreaInsets`) – odstęp od góry i dołu z prawdziwych wymiarów pasków systemowych.

### 1.10. Backend bez Dockera do testów aplikacji (2026-12-07)

- **Problem:** Docker Desktop nie wystartował (silnik nie odpowiadał), więc nie było PostgreSQL ani RabbitMQ.
- **Rozwiązanie:** `gradlew bootTestRun` – Spring Boot uruchamia aplikację z classpathem testowym, czyli z H2 w pamięci, schematem z encji i testowym sekretem JWT. Wystarcza do klikania po aplikacji; migracje Flyway (V2, V3) trzeba i tak sprawdzić na PostgreSQL.

### 1.1. MIUI gubi SMS-y, gdy aplikacja jest zamknięta (2026-11-30)

- **Kontekst:** test prototypu na Xiaomi Redmi Note 7 (Android 10, MIUI). Aplikacja zamknięta przez przesunięcie na liście ostatnich aplikacji.
- **Problem:** system zabija proces (`SwipeUpClean`), a przy kolejnym SMS-ie odmawia uruchomienia odbiornika: `Unable to launch app … for broadcast SMS_RECEIVED: process is not permitted to auto start`. SMS **przepada bezpowrotnie** – broadcast nie jest kolejkowany na później.
- **Obserwacja kontrastowa:** połączenie przychodzące w tej samej sytuacji **zostało wykryte**, bo system telefonii sam wiąże usługę `CallScreeningService` (rola „aplikacja do filtrowania połączeń”) i uruchamia przy tym proces aplikacji, omijając blokadę Autostartu.
- **Rozwiązanie (planowane):** ekran w aplikacji sprawdzający uprawnienia, rolę Call Screening, Autostart i ograniczenia baterii, z przyciskami do ustawień (ROADMAP P1-15). Rola Call Screening zostaje w projekcie jako najbardziej niezawodne źródło połączeń. Do sprawdzenia: zachowanie z włączonym Autostartem (P0-1).
- **Do pracy:** rozdział o ograniczeniach platformy Android i nakładek producentów. Dobry przykład, że „zgodne z dokumentacją Androida” ≠ „działa na telefonie użytkownika”. Logi w `mobile/modules/callback-sensors/SPIKE.md`.

### 1.2. Operator wysyła SMS-y „podszyte” pod numer dzwoniącego (2026-11-30)

- **Kontekst:** test nieodebranego połączenia z dzwonieniem do przekroczenia czasu (~30 s).
- **Problem:** w trakcie dzwonienia przyszły 2 SMS-y od usługi poczty głosowej operatora z **numerem dzwoniącego jako nadawcą**: „Numer … dzwonil do Ciebie … ale nie nagral wiadomosci”. System uznałby je za SMS-y od tej osoby – jedno nieodebrane połączenie od kontaktu CRITICAL dałoby 3 alarmy.
- **Rozwiązanie (planowane):** SMS od numeru, który w ciągu ~2 minut miał nieodebrane połączenie, jest dołączany do tego połączenia zamiast tworzyć nowe zdarzenie (READAI §9, ROADMAP P1-14).
- **Do pracy:** przypadek skrajny wykryty dopiero testem na prawdziwym urządzeniu i u prawdziwego operatora – argument za testami terenowymi.

### 1.3. Stan połączenia bez numeru dzwoniącego (2026-11-30)

- **Kontekst:** broadcast `PHONE_STATE` z uprawnieniami `READ_PHONE_STATE` i `READ_CALL_LOG`.
- **Problem:** dokumentacja Androida obiecuje numer w `EXTRA_INCOMING_NUMBER`, gdy aplikacja ma `READ_CALL_LOG`. Na testowanym telefonie numer **nigdy nie przyszedł**; system odrzucał drugi broadcast (`Permission Denial … requires READ_PRIVILEGED_PHONE_STATE`). Z kolei `CallScreeningService` podaje numer, ale nie wie, jak połączenie się skończyło. Odrzucone i nieodebrane połączenie dają te same stany (RINGING → IDLE).
- **Rozwiązanie (planowane, P0-2):** po przejściu do IDLE odczytać ostatni wpis rejestru połączeń (`CallLog`): numer, typ (MISSED / REJECTED / INCOMING / OUTGOING), czas trwania. Jedno źródło daje też połączenia wychodzące, potrzebne do automatycznego zamykania przypomnień.
- **Do pracy:** porównanie źródeł zdarzeń (tabela A/B/C/D w `SPIKE.md`) – uzasadnienie wyboru architektury modułu natywnego.

### 1.4. Numery w różnych formatach (2026-11-30)

- **Problem:** to samo połączenie/SMS z tego samego numeru: źródło SMS podaje `+48732…`, Call Screening podaje `732…` (bez prefiksu).
- **Rozwiązanie (planowane, P0-5):** normalizacja do E.164 (biblioteka libphonenumber) przy zapisie kontaktu i przy dopasowaniu zdarzenia.

### 1.5. Odczyt powiadomień zmienia treść SMS-a (2026-11-30)

- **Problem:** `NotificationListenerService` przy kilku SMS-ach od jednej osoby podaje treść „2 wiadomości | …” (grupowanie MIUI). Słowa kluczowe byłyby wyszukiwane w zmienionym tekście. Po zabiciu procesu przestaje działać.
- **Rozwiązanie:** to źródło zostanie usunięte (P0-2); SMS-y tylko z broadcastu `SMS_RECEIVED`.

### 1.6. Gradle na Windowsie: „Unable to establish loopback connection” (2026-11-30)

- **Problem:** budowa APK przerywana błędem `UnixDomainSockets.connect: Invalid argument`. JDK 21 na Windowsie używa gniazd Unix-domain w katalogu tymczasowym; ścieżka do niego była za długa / nieobsługiwana w środowisku uruchomieniowym.
- **Rozwiązanie:** wskazać krótki katalog dla gniazd: `$env:JAVA_TOOL_OPTIONS = "-Djdk.net.unixdomain.tmpdir=C:\Users\<user>\gtmp"`, plus `JAVA_HOME` na JDK 21 i `ANDROID_HOME` na SDK.
- **Do pracy:** sekcja o środowisku deweloperskim (krótko).

### 1.7. MIUI blokuje instalację przez USB (2026-11-30)

- **Problem:** `adb install` kończy się `INSTALL_FAILED_USER_RESTRICTED`. Telefon wcześniej niewidoczny w `adb`, bo był w trybie MTP bez debugowania USB.
- **Rozwiązanie:** włączyć debugowanie USB; w MIUI dodatkowo „Instalacja przez USB”, która wymaga **karty SIM** i konta Mi. Po włożeniu karty instalacja przeszła.
- **Do pracy:** wymagania środowiska testowego.

### 1.8. Metro nie startuje bez TypeScriptu (2026-11-30)

- **Problem:** `npx expo start` kończy się błędem o brakującym TypeScripcie, bo moduł natywny ma plik `index.ts`.
- **Rozwiązanie:** `typescript` i `@types/react` jako zależności deweloperskie; Expo samo wygenerowało `tsconfig.json`. Wersja debug aplikacji pobiera JS z Metro – przez USB wymaga `adb reverse tcp:8081 tcp:8081`.

### 1.9. Błędne odczytanie wymagań: „wiadomości zagrożeniowe” (2026-11-30)

- **Problem:** „wiadomości zagrożeniowe” z tematu zostały początkowo zinterpretowane jako alerty RCB (Cell Broadcast). Prototyp dostał nawet próbę odbioru tych alertów.
- **Rozwiązanie:** doprecyzowanie z autorem: to zwykłe SMS-y zawierające słowa alarmowe zdefiniowane przez użytkownika. RCB trafiło do „poza zakresem” (ROADMAP §4); Android i tak nie udostępnia tych alertów zwykłym aplikacjom. Od tego czasu wymagania są spisane w READAI.md i każda większa zmiana jest z nim porównywana.
- **Do pracy:** rozdział o analizie wymagań – warto pokazać, że doprecyzowanie pojęć z tematu zmieniło architekturę.

---

## 2. Decyzje projektowe

### 2.1. Punktacja: rola kontaktu + najsilniejsze słowo kluczowe (2026-11-30)

- Role NONE / LOW / MEDIUM / HIGH / CRITICAL = 0 / 10 / 25 / 50 / 80 pkt, progi poziomów 25 / 50 / 80. **Rola = poziom zwykłej wiadomości od tej osoby**, co czyni konfigurację intuicyjną dla użytkownika.
- Słowa kluczowe: poziomy 25 / 40 / 55 i **liczy się tylko najsilniejsze dopasowane słowo**. Przy sumowaniu „pilne pilne pomocy” od obcej osoby przebiłoby wiadomość od babci.
- Weryfikacja scenariuszami S1–S8 (READAI §3, §7.2), np. rodzice (25) + „POMOCY” (55) = 80 → CRITICAL; słabo znany (10) + „POMOCY” = 65 → HIGH.
- Rola NONE ma znaczenie tymczasowe (READAI §13.1).
- **Do pracy:** rozdział o algorytmie priorytetyzacji; tabela scenariuszy jako przypadki testowe.

### 2.2. Słowa kluczowe ignorują polskie znaki (2026-11-30)

- „pomoz” pasuje do „pomóż”. Tekst w stresie i na starszych telefonach często jest pisany bez ogonków; fałszywy alarm jest tańszy niż przeoczony.
- Pułapka implementacyjna: normalizacja Unicode NFD nie rozkłada litery „ł” – trzeba ją zamienić osobno.
- **Implementacja (2026-12-12, P0-8):** `KeywordMatcher` – szczegóły w §2.15.

### 2.44. Testy integracyjne na PostgreSQL i RabbitMQ (2026-12-29, P2-8)

- **Po co:** testy na H2 nie uruchamiają migracji ani brokera, więc nie wykryłyby błędu w SQL dla PostgreSQL (jak w §1.19) ani w konfiguracji kolejek.
- **Narzędzie:** Testcontainers uruchamia na czas testów te same obrazy co `docker-compose.yml` i usuwa je po zakończeniu. Baza dewelopera nie jest używana.
- **Konfiguracja:** testy czytają produkcyjne `application.properties`: migracje Flyway, `ddl-auto=validate`, ponowienia 1, 2 i 4 s. Zmienione są tylko dane dostępowe, włączenie odbiorców i limit prób.
- **Podział:** `./gradlew test` (272 testy, H2, bez Dockera) i `./gradlew integrationTest` (9 przypadków). Zwykła praca nie wymaga więc Dockera.

| Test | Co sprawdza | Wynik |
|---|---|---|
| Droga zdarzenia (3 poziomy) | zdarzenie z API trafia do bazy, kolejki i wysyłki z właściwym priorytetem; pilne tylko CRITICAL i HIGH | poniżej 1 s |
| Awaria brokera | przy wyłączonym RabbitMQ API przyjmuje zdarzenie, a wpis czeka w Outbox; po powrocie brokera push wychodzi | nic nie ginie |
| Chwilowy błąd pusha | druga próba się udaje, kolejka błędów pusta | 2 próby |
| Stały błąd pusha | po 4 próbach wiadomość jest w `callback.queue.dlq` | ok. 7 s |
| To samo zdarzenie 8 razy naraz | jeden wpis w bazie i jeden push (UNIQUE w PostgreSQL) | bez duplikatu |
| Migracje | V1–V17 na pustej bazie oraz z kontem, kontaktem i słowem zapisanymi w V1 | dane zachowane |

- **Jak wyłączany jest broker:** `rabbitmqctl stop_app` w kontenerze. Zatrzymanie całego kontenera zmieniłoby jego port i test nie mógłby się połączyć ponownie.
- **Czego testy nie obejmują:** prawdziwego FCM (podmieniona bramka) i telefonu.

### 2.43. Backend w Dockerze (2026-12-29, P2-9)

- **Po co:** serwer uruchamia się tak samo na każdym komputerze z Dockerem, bez instalowania Javy.
- **Budowanie w dwóch etapach:** pierwszy obraz ma JDK i kompiluje projekt, a do drugiego trafia samo JRE i gotowy plik JAR. Zależności są pobierane przed skopiowaniem kodu, więc zmiana w kodzie nie pobiera ich od nowa.
- **Bezpieczeństwo:** proces działa jako zwykły użytkownik `callback`. Hasła i sekret JWT dochodzą dopiero przy uruchomieniu, ze zmiennych środowiskowych. `.dockerignore` nie wpuszcza do obrazu `.env` ani klucza Firebase.
- **Kolejność startu:** `depends_on` z warunkiem `service_healthy`, czyli backend rusza, gdy baza i broker odpowiadają, a nie gdy tylko się włączyły.
- **Sprawdzanie stanu:** Spring Boot Actuator, publicznie tylko `/actuator/health/liveness`. Liveness celowo nie zależy od brokera: przy jego awarii backend dalej przyjmuje zdarzenia do Outbox, więc nie jest zepsuty.
- **Pamięć:** limit kontenera 768 MB, Java używa najwyżej 75% na stertę.
- **Ograniczenie:** prawdziwa wysyłka FCM wymagałaby przekazania klucza Firebase do kontenera; dziś backend czyta go tylko z zasobów aplikacji.

### 2.42. Słowa alarmowe bez wyrażeń regularnych (2026-12-29, P3-3)

- **Stan:** tabela `emergency_keywords` miała od V1 kolumny `is_regex` i `is_active`, których kod nigdy nie czytał.
- **Decyzja:** kolumny usunięte (V17). Słowa dopasowuje `KeywordMatcher` od początku wyrazu, a użytkownik aplikacji nie pisze wyrażeń regularnych. Znika też ryzyko ReDoS, czyli wzorca, który potrafi zająć procesor na długo.
- **Wyłączanie słowa:** wystarcza usunięcie i ponowne dodanie, więc `is_active` nie jest potrzebne.
- **API:** `POST` i `GET /api/v1/keywords` zamiast `/create` i `/get`; czynność określa metoda HTTP, a adres nazywa zasób.

### 2.41. Język aplikacji, puste ekrany i kolor krytyczny (2026-12-22, P1-19)

- **Język:** teksty typu „ktoś ważny”, „mniej ważny”, „kogo pilnować” oceniały ludzi i brzmiały nienaturalnie. Teraz priorytet ma kontakt albo wiadomość, a nie człowiek. Gdy nic nie czeka, ekran Start wita po imieniu i mówi „Na ten moment nie masz żadnych priorytetowych powiadomień”.
- **Puste ekrany:** Kontakty i Słowa bez wpisów wyglądały jak niedokończone. Zalecenia Nielsen Norman Group (Kate Kaplan, 2021, https://www.nngroup.com/articles/empty-state-interface-design/, dostęp 2026-12-22): nie zostawiać pustego miejsca, wyjaśnić w nim, co się tu pojawi i jak to dodać, oraz dać bezpośrednie wejście w zadanie. Stąd: ikona, jedno zdanie po co, przycisk, trzy przykłady otwierające wypełniony formularz i link do „Jak to działa”. Przykłady niczego nie zapisują same.
- **Kolor krytyczny:** fiolet był też kolorem zwykłych przycisków, więc nie mówił o pilności. Teraz czerwony `#C62828` (biały tekst 5,6:1), zawsze z nazwą poziomu. Zmienia to decyzję z §2.39, że czerwony jest tylko dla błędów. Żeby czerwony nie stracił znaczenia, ustawienia do poprawienia mają teraz brązowy `#8A5300`.
- **Fałszywy brak połączenia:** ekran konfiguracji pokazywał ostatni błąd wysyłki, nawet gdy aplikacja właśnie pobrała dane z serwera. Błąd starszy niż ostatnie udane pobranie jest teraz pomijany.
- **Imię:** wymagane w formularzu aplikacji, opcjonalne w API, bo starsze konta go nie mają (NULL). Bez imienia powitanie zależy od pory dnia.

### 2.40. Rejestracja: najpierw potwierdzony numer, potem konto (2026-12-22, P1-17)

- **Problem:** numer był sprawdzany tylko pod względem długości (123456789 przechodziło), nikt nie sprawdzał, czy należy do użytkownika, a z hasła wymagane było tylko 8 znaków.
- **Decyzja:** trzy kroki: numer → kod SMS → e-mail i hasło. Poprawny kod serwer zamienia na jednorazowy token, a numer konta bierze z tego tokenu. Gdyby aplikacja podawała numer drugi raz przy zakładaniu konta, można by potwierdzić jeden numer, a zapisać inny.
- **Numer:** przy rejestracji musi być komórkowy (libphonenumber: typ `MOBILE`). W kontaktach zostaje łagodniejsze sprawdzenie, bo ważna osoba może dzwonić z telefonu stacjonarnego.
- **Zgadywanie kodu:** 6 cyfr to milion możliwości, a jeden kod ma 5 prób, więc szansa trafienia to 5 na milion. Kod działa 10 minut. Błędna próba zapisuje się mimo wyjątku (`noRollbackFor`), a wiersz jest blokowany, więc równoległe żądania nie omijają limitu.
- **Zasypywanie SMS-ami:** jeden numer dostaje kod najwyżej co 60 s i 5 razy na dobę, a jeden adres IP może poprosić o 10 kodów na godzinę. Nieudana wysyłka nie zużywa limitu numeru.
- **Przechowywanie:** kod jako BCrypt, bo skrót SHA-256 z 6 cyfr da się odwrócić, sprawdzając wszystkie możliwości; token (256 losowych bitów) jako SHA-256. Wiersze starsze niż doba są usuwane, żeby nie trzymać numerów osób, które nie dokończyły rejestracji.
- **Hasło:** co najmniej 8 znaków, mała i wielka litera, cyfra, znak specjalny (decyzja autora pracy). Serwer sprawdza to niezależnie od aplikacji. Limit 72 bajtów wynika z BCrypt. Powtórzenie hasła sprawdza tylko aplikacja, bo chroni przed literówką, a nie przed atakiem.
- **Do sprawdzenia przed użyciem w pracy:** nowsze zalecenia NIST (SP 800-63B) stawiają długość hasła ponad wymóg różnych rodzajów znaków. Źródło nie było tu weryfikowane.
- **SMS:** interfejs `SmsGateway`; domyślnie symulacja z kodem w logu. Prawdziwy dostawca wymaga konta i opłat, więc czeka na decyzję.

### 2.39. Jasny, czytelny wygląd aplikacji (2026-12-22, P1-16)

- **Problem:** fioletowe tło ze złotymi akcentami było trudne w czytaniu. Pomiar starej wersji: podpowiedzi w polach miały kontrast 2,45:1, ramki 1,6–3,1:1, a 31 z 57 ustawień rozmiaru tekstu było poniżej 16. Złoty oznaczał jednocześnie przycisk, link, błąd, nagłówek i poziom krytyczny. Osiem akcji było samym tekstem, bez wymaganego miejsca do dotknięcia.
- **Decyzja:** ciemny tekst na jasnym tle. Przegląd badań Nielsen Norman Group: przy normalnym wzroku jasne tło daje zwykle lepsze wyniki, a przewaga rośnie, gdy tekst jest mniejszy (https://www.nngroup.com/articles/dark-mode/). Część osób z zaćmą czyta lepiej na ciemnym tle, więc tryb ciemny może kiedyś wrócić jako opcja.
- **Kontrast (policzony wzorem WCAG 2.2):** tekst na tle 16,2:1, tekst pomocniczy 6,8:1, biały na fioletowym 10:1, tekst na złotym 10,9:1, obrys pola 3,9:1. Wymagania: 4,5:1 dla tekstu (https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum.html) i 3:1 dla elementów sterujących (https://www.w3.org/WAI/WCAG22/Understanding/non-text-contrast.html).
- **Poziomy:** krytyczny fioletowy, wysoki złoty, pozostałe jasne; zawsze z nazwą, bo kolor nie może być jedyną informacją (https://www.w3.org/WAI/WCAG22/Understanding/use-of-color.html). Czerwony wyłącznie dla błędów, ostrzeżeń i usuwania.
- **Czcionka:** Atkinson Hyperlegible Next (Braille Institute, licencja OFL), zaprojektowana dla osób słabowidzących – litery i cyfry trudno pomylić, dlatego zero jest przekreślone (https://www.brailleinstitute.org/freefont/). Polskie znaki sprawdzone w pliku czcionki.
- **Dotyk i ikony:** miejsca dotyku min. 48 dp (https://support.google.com/accessibility/android/answer/7101858?hl=en), ikony zakładek zawsze z podpisem (https://www.nngroup.com/articles/icon-usability/).
- **Mniej treści:** ekran Start odpowiada na dwa pytania – kto czeka i czy aplikacja działa. Usunięty pasek liczników ról i samoczynnie zmieniające się podpowiedzi (użytkownicy przeoczają taką treść: https://www.nngroup.com/articles/auto-forwarding/); wyjaśnienia są jako zwykły tekst w „Jak to działa”.
- **Rzeczy techniczne poza zasięgiem użytkownika:** dziennik zdarzeń, kolejka wysyłki i treść ostatniego błędu są na osobnym ekranie, który pojawia się tylko w wersji deweloperskiej uruchomionej z `EXPO_PUBLIC_DEV_TOOLS=1`. Użytkownik widzi zdania typu „Brak połączenia. Sprawdź internet i spróbuj ponownie.”
- **Brak danych to nie „nic się nie dzieje”:** gdy nie udało się pobrać przypomnień, Start nie pokazuje „Nikt nie czeka” ani „CallBACK działa”, tylko komunikat o braku połączenia.
- Źródła internetowe: dostęp 2026-12-22.

### 2.38. Diagramy UML jako tekst w PlantUML, skupione na projekcie (2026-12-20, P3-6)

- **Zakres:** praca opisuje przede wszystkim projekt systemu, więc diagramy pokazują zachowanie i strukturę danych, a nie klasy i wywołania metod. Zamiast planowanych sekwencji technicznych (kontroler → potok → Outbox) jest jedna sekwencja na poziomie aktorów (nadawca, telefon, serwer, użytkownik) dla scenariusza S1. Szczegóły kodu opisują notatki i rozdział implementacji.
- **Zestaw:** przypadki użycia; aktywność „pierwsze uruchomienie”; obsługa zdarzenia jako trzy osobne diagramy aktywności – telefon (z alarmem lokalnym), serwer (nadanie priorytetu), użytkownik (reakcja i przypomnienia). Pierwsza wersja była jednym diagramem z torami, ale po wydruku była nieczytelna (za szeroka, linie przechodziły między torami); ERD; wdrożenie (telefon, serwer, kontenery, FCM); maszyna stanów przypomnienia; sekwencja S1.
- **Dlaczego PlantUML:** diagram jest plikiem tekstowym w repozytorium – zmiana w projekcie to kilka linii i ponowne wygenerowanie obrazu, a historia zmian jest w Git. Ma pełną notację UML (Mermaid nie ma porządnego diagramu przypadków użycia).
- **Układ bez Graphviza:** `!pragma layout smetana` – wbudowany układacz PlantUML, więc do generowania wystarczy Java. Ograniczenie: ignoruje położenie notatek (`note bottom of`), dlatego w diagramie przypadków użycia warunki są w opisie pod rysunkiem, a nie w notatkach.
- **Wygląd:** czarno-biały, bez cieni i bez tytułów w obrazie (podpis jest pod rysunkiem w pracy).

### 2.37. Dane dostępowe w pliku `.env` (2026-12-19, P2-6)

- **Problem:** hasła do bazy i brokera były wpisane wprost w `docker-compose.yml`, `application.properties`, `build.gradle` i README – trafiały do repozytorium i do każdego zrzutu ekranu konfiguracji.
- **Decyzja:** jeden plik `.env` w katalogu głównym, w `.gitignore`; w repozytorium tylko wzór `.env.example` z wartościami „zmien-to-haslo”.
  - `docker compose` czyta `.env` sam; w pliku są zwykłe odwołania `${DB_PASSWORD}`. Rozważana była postać `${DB_PASSWORD:?komunikat}` (Compose przerywa start bez pliku), ale odrzucona – plik konfiguracji ma być czytelny także jako ilustracja w pracy. Bez `.env` Compose pokazuje ostrzeżenie o pustej zmiennej, a obraz PostgreSQL i tak odmawia startu bez hasła.
  - Spring Boot nie czyta `.env` sam z siebie; `spring.config.import=optional:file:../.env[.properties]` każe mu potraktować plik jak zwykłe `properties` (format `KLUCZ=wartość` jest ten sam). `optional:` – bez pliku zmienne można podać jako zmienne środowiskowe (np. na serwerze).
  - Bez wartości domyślnych w `application.properties` – inaczej hasło dalej byłoby w repozytorium.
  - Healthcheck bazy używa zmiennych z kontenera (`$${POSTGRES_USER}`), więc nie powtarza nazwy użytkownika.
- **Przy okazji (zakres P2-6):** porty kontenerów tylko na `127.0.0.1` – baza i broker nie są widoczne z sieci lokalnej, a backend łączy się z `localhost`; `show-sql=false` (zapytania SQL z danymi nie trafiają do logu); logi Flyway z DEBUG na INFO.
- **Zgodność:** lokalny `.env` ma dotychczasowe wartości, bo istniejące wolumeny PostgreSQL i RabbitMQ zapamiętały użytkownika i hasło przy pierwszym starcie – zmiana hasła wymaga zmiany w bazie albo nowego wolumenu.

### 2.36. Testy klasyfikacji w dwóch warstwach (2026-12-13, P1-1)

- **Problem:** scenariusze S1–S8 (`PriorityScenariosTest`) sprawdzały osiem konkretnych przypadków przez całe API. Nie pokazywały, czy progi są ustawione dokładnie na granicach, ani jak zachowują się wszystkie kombinacje roli i słowa.
- **Decyzja:** dwie warstwy testów.
  - `ClassificationMatrixTest` – czysta logika (`PriorityEvaluator` + obie strategie, bez Springa, bazy i HTTP). Progi sprawdzane parami po obu stronach granicy (24/25, 49/50, 79/80) i pełna macierz: 5 ról + nieznany numer × brak słowa i trzy poziomy słowa, z wyliczoną sumą punktów. Działa w ułamku sekundy, więc nadaje się do szybkiego sprawdzania zmian kalibracji.
  - `ClassificationEdgeCasesTest` – przypadki z READAI §7.3 i §9 przez HTTP, bo zależą od kilku kroków potoku naraz (normalizacja numeru, dopasowanie słów, typ zdarzenia).
- **Wnioski z macierzy (materiał do pracy):** słowo „wysokie” (40) podnosi kontakt HIGH do CRITICAL (90), a słowo „średnie” (25) kontakt MEDIUM do HIGH (50). Kontakt NONE ze słowem „wysokim” zostaje na MEDIUM (40). Nieznany numer nie przekroczy HIGH (maks. 55), czyli obca osoba nigdy nie wywoła alarmu krytycznego – zgodnie z intencją READAI §7.2.
- **Wynik:** 47 nowych przypadków, cały backend 246 testów bez błędów. Kod produkcyjny bez zmian.

### 2.35. Lokalny alarm bez internetu (2026-12-13, P1-13)

- **Co robi:** SMS albo nieodebrane połączenie od kontaktu z rolą krytyczną (kopia kontaktów na telefonie z P1-12) → po 10 s telefon sprawdza, czy zdarzenie wciąż czeka w buforze wysyłki. Jeśli tak (brak sieci, serwer nie odpowiada), sam pokazuje alarm na kanale krytycznym i powtarza go co 5 min. Jedno powiadomienie na osobę, z licznikiem połączeń i wiadomości.
- **Przekazanie serwerowi:** zdarzenie wysyłane jest z tym samym `eventId` co zawsze (P1-10). Po odpowiedzi serwera lokalny alarm o tym zdarzeniu znika, a telefon pobiera przypomnienia z serwera (P1-12) – stamtąd dalej idą przypomnienia. Brak duplikatów.
- **„Czy serwer potwierdził”** = czy zdarzenia nie ma już w buforze (`EventOutbox.contains`). Nie trzeba osobnego stanu – bufor i tak usuwa zdarzenie dopiero po odpowiedzi serwera.
- **AlarmManager zamiast WorkManagera:** WorkManager w trybie uśpienia potrafi przesunąć zadanie o kilkanaście minut (§2.32), a alarm o babci bez internetu nie może czekać. `setExactAndAllowWhileIdle` budzi telefon o czasie także w trybie uśpienia; na Androidzie 12+ bez zgody na dokładne alarmy – wersja przybliżona.
- **Rytm 5 min** = domyślny `critical-interval` serwera; telefon nie zna ustawień serwera bez sieci.
- **„Zareagowałem”** na lokalnym alarmie kończy lokalne przypomnienia o tej osobie; zdarzenie i tak trafi na serwer, który po powrocie sieci może otworzyć przypomnienie – świadome uproszczenie (odpowiedź użytkownika nie jest przekazywana na serwer).
- **Uproszczenia (READAI §8.6):** tylko rola krytyczna, bez słów kluczowych („POMOCY” od nieznanego numeru bez internetu nie podniesie alarmu); terminy z AlarmManager nie przetrwają restartu telefonu – po restarcie alarm wróci dopiero przy następnym zdarzeniu albo po wysłaniu zaległych zdarzeń.

### 2.34. Reguły powiadomień a kanały Androida (2026-12-13, P1-11)

- **Źródło prawdy – serwer** (P1-6): reguły są przypisane do konta, więc przetrwają reinstalację i zmianę telefonu. Telefon trzyma kopię, żeby zbudować kanały także bez sieci (P1-13).
- **Kanał nie daje się zmienić:** od Androida 8 dźwięk, wibrację i „Nie przeszkadzać” ustawia się na kanale, a po jego utworzeniu może je zmienić tylko użytkownik w ustawieniach systemu. Co gorsza, usunięty kanał utworzony ponownie z tym samym identyfikatorem wraca ze starymi ustawieniami. Dlatego zmieniona reguła dostaje nowy identyfikator (`callback_critical_loud_short_dnd`), a stary kanał jest usuwany. Reguła domyślna zachowuje identyfikator z danych pusha (`callback_critical`), żeby FCM (gdy zostanie podłączony) trafiał we właściwy kanał.
- **Koszt:** zmiana reguły kasuje ręczne poprawki użytkownika w ustawieniach systemowych tego kanału (np. włączone tam „Nie przeszkadzać”). Ekran kontroli (P1-15) pokaże wtedy brak. Przy pushu FCM ze zmienioną regułą serwer musiałby podawać nowy identyfikator kanału – do zrobienia razem z podłączeniem FCM.
- **Mapowanie:** alarm → dźwięk budzika (`USAGE_ALARM`), ważność wysoka; głośno → dźwięk powiadomienia, ważność wysoka (wyskakuje na ekranie); zwykły → ważność domyślna; cisza → bez dźwięku, a przy braku wibracji ważność niska.
- **Wartości domyślne na telefonie = na serwerze:** w teście wyszło, że kopia na telefonie miała dla poziomu wysokiego omijanie „Nie przeszkadzać”, a serwer nie – telefon tworzył przez to zbędny kanał. Poprawione; P1-12 tworzył kanał wysoki z omijaniem DND, teraz domyślnie bez (jak na serwerze).
- **„posłuchaj”:** próbne powiadomienie na kanale poziomu, znika po 15 s – najprostszy sposób, żeby użytkownik usłyszał wybór.

### 2.33. Ekran kontroli ustawień zamiast przełączania ich za użytkownika (2026-12-13, P1-15)

- **Tylko pokazuje i otwiera:** Android nie pozwala aplikacji samej włączyć Autostartu, wyłączyć oszczędzania baterii ani omijania „Nie przeszkadzać” – i dobrze, bo to decyzje użytkownika. Ekran mówi, czego brakuje i dlaczego to ważne, a przycisk otwiera dokładnie ten ekran systemu, na którym trzeba to zmienić.
- **Autostart MIUI:** Xiaomi nie udostępnia stanu Autostartu innym aplikacjom. Zamiast zgadywać, użytkownik po włączeniu klika „Mam włączone” (zapis w `SharedPreferences`). Ekran Autostartu otwierany po nazwie klasy Centrum zabezpieczeń, z zapasem na ekran „O aplikacji”, gdy klasa się zmieni.
- **Bateria:** systemowe okno `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (jedno kliknięcie) zamiast listy wszystkich aplikacji. Wymaga uprawnienia `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`; Google Play dopuszcza je tylko dla aplikacji, których główna funkcja wymaga działania w tle – CallBACK (alarm o ważnych osobach) się w tym mieści, ale przy publikacji trzeba to uzasadnić.
- **„Nie przeszkadzać”:** sprawdzany jest kanał „Krytyczne” (`canBypassDnd`), bo o omijaniu decyduje ustawienie kanału, nie samej aplikacji (§2.32).
- **Punkty, które nie dotyczą telefonu** (np. Autostart na telefonie innym niż Xiaomi), są ukrywane, żeby lista nie straszyła niepotrzebnie.

### 2.32. Przypomnienia na telefonie bez FCM (2026-12-13, P1-12)

- **Dlaczego bez FCM:** projekt nie ma jeszcze pliku `google-services.json` (konto Firebase), więc serwer wysyła pushe tylko na sucho. Zamiast czekać, telefon sam pyta serwer o otwarte przypomnienia: po wysłaniu zdarzenia, po odpowiedzi, po otwarciu aplikacji i tuż po najbliższym `nextReminderAt` (WorkManager). Serwer pozostaje źródłem prawdy – telefon niczego nie liczy, tylko pokazuje. Push FCM, gdy zostanie podłączony, tylko przyspieszy to samo pobranie.
- **Koszt:** WorkManager przy uśpionym telefonie może się spóźnić (w teście ok. 20–30 s; w trybie głębokiego uśpienia nawet kilka minut). Dla przypomnień co 5 i 30 minut to akceptowalne; natychmiastowy alarm przy braku sieci to osobne zadanie (P1-13).
- **Jedno powiadomienie na osobę:** identyfikator powiadomienia = identyfikator przypomnienia. Kolejne zdarzenia od tej samej osoby aktualizują treść („1 nieodebrane, 2 wiadomości”), a dźwięk wraca tylko wtedy, gdy serwer naprawdę przypomniał (`remindersSent`) albo doszło nowe zdarzenie (`lastEventAt`). Inaczej każde otwarcie aplikacji dzwoniłoby od nowa.
- **Przyciski:** „Zareagowałem” (`YES`) zamyka, „Nie” (`NO`) – przypominaj dalej, „Oddzwoń” otwiera wybieranie numeru; samo połączenie wychodzące zamyka przypomnienie na serwerze (P1-2), więc nie trzeba osobno wysyłać `CALLED_BACK`. Odpowiedź idzie przez WorkManager – kliknięcie bez internetu nie ginie.
- **Kanały:** dźwięk, wibrację i „Nie przeszkadzać” ustawia się na kanale Androida i po utworzeniu kanału zmienić je może już tylko użytkownik w ustawieniach systemu. Dlatego reguły z serwera (P1-6) wpłyną na kanały w P1-11, a nie przez nadpisywanie istniejących.
- **Treść na ekranie blokady:** widoczność `PRIVATE` – na zablokowanym ekranie bez treści, zgodnie z zasadą, że push nie niesie nadawcy ani treści.

### 2.31. Wysyłka zdarzeń w tle i tokeny w module natywnym (2026-12-12, P1-10)

- **Kod natywny zamiast JS:** zdarzenia przychodzą, gdy aplikacja jest zamknięta (test P0-1: proces podnosi system dla odbiornika SMS i usługi Call Screening, ale warstwa JS się wtedy nie uruchamia). Wysyłka w Kotlinie przez WorkManager działa bez JS, przeżywa zabicie procesu i restart telefonu oraz sama czeka na sieć. Alternatywa – zadanie JS w tle (Headless JS) – wymagałaby uruchamiania całego środowiska React Native dla każdego SMS-a i podlega ograniczeniom uruchamiania usług w tle od Androida 8.
- **Tokeny w jednym miejscu:** kod natywny musi mieć token, a refresh token jest jednorazowy (P1-8, §2.24). Dwa niezależne miejsca odświeżania (JS i usługa w tle) prędzej czy później użyłyby tego samego tokenu dwa razy, a serwer uznałby to za kradzież i unieważnił sesję. Dlatego tokeny trzyma `SessionStore` (natywny), odświeża pod jedną blokadą, a JS prosi go o access token. Po 401 JS przekazuje odrzucony token – odświeżenie następuje tylko, jeśli to nadal bieżący token, więc kilka równoległych 401 daje jedno odświeżenie.
- **Szyfrowanie:** sesja w `SharedPreferences` jako JSON zaszyfrowany AES-256-GCM kluczem wygenerowanym w Android Keystore (klucz nie opuszcza Keystore, tak jak w SecureStore). Bez dodatkowej biblioteki (`security-crypto` jest wycofywana).
- **Bufor i ponowienia:** zdarzenie usuwane z bufora dopiero po odpowiedzi serwera; brak sieci, 429 i 5xx → ponowienie (odstęp liniowy od 30 s – wykładniczy dochodziłby szybko do godzin); błąd danych (400 itd.) → zdarzenie odrzucone, żeby nie blokowało kolejnych. Kolejność wysyłki = kolejność zdarzeń. Otwarcie aplikacji i zalogowanie kasują zaległe odczekiwanie.
- **`eventId`:** identyfikator z dziennika czujników, nadany w chwili odebrania zdarzenia – ponowna wysyłka po zerwanym połączeniu daje na serwerze `DUPLICATE`, nie drugie zdarzenie.
- **Prywatność:** bez zalogowanego konta zdarzenia nie są buforowane, a wylogowanie usuwa bufor – treść SMS-ów nie zostaje na telefonie bez potrzeby. Do bufora trafia pełna treść SMS-a (dziennik diagnostyczny trzyma skróconą).
- **Znane ryzyko:** jeśli serwer obróci refresh token, a odpowiedź nie dotrze do telefonu (zerwane połączenie w trakcie), telefon zostanie ze zużytym tokenem i następne odświeżenie zakończy sesję. Skutek: ponowne logowanie, zdarzenia czekają w buforze. Rozwiązanie (okres karencji dla poprzedniego tokenu) – ewentualnie później.

### 2.30. Połączenia z rejestru połączeń, bez odczytu powiadomień (2026-12-12, P0-2)

- **Dlaczego rejestr:** na MIUI broadcast stanu połączenia nie podaje numeru, a Call Screening nie wie, jak połączenie się skończyło. Ostatni wpis rejestru po IDLE daje numer, typ i czas trwania naraz, a do tego połączenia wychodzące, których żadne inne źródło nie widzi. Typ (nie czas) decyduje o „nieodebranym” – MIUI wpisuje przy nieodebranym czas dzwonienia.
- **Kiedy czytać:** system dopisuje wpis chwilę po IDLE, więc odczyt jest opóźniony (1,5 s) i ponawiany (2 s, 3 s). `goAsync()` utrzymuje odbiornik przy życiu, łącznie poniżej limitu 10 s. Wpis starszy niż 10 min od końca połączenia jest pomijany (to poprzednie połączenie).
- **Raz na wpis:** IDLE przychodzi zwykle dwa razy; `_ID` ostatnio zgłoszonego wpisu leży w `SharedPreferences`, więc drugi odczyt nic nie zgłasza.
- **Zastrzeżony numer:** `NUMBER_PRESENTATION ≠ ALLOWED` lub pusty numer → `sender = null` (serwer traktuje jak nieznany, READAI §7.2).
- **Co usunięte i dlaczego:** odczyt powiadomień (D) zmieniał treść SMS-ów (grupowanie MIUI) i nie działał po zabiciu procesu; RCB jest poza zakresem. Mniej uprawnień = prostsze uzasadnienie w pracy.
- **Call Screening zostaje** nie tylko dla numeru: system telefonii wiąże tę usługę i przy okazji podnosi proces aplikacji (test 2026-12-12 – sekundę po usunięciu z ostatnich), z czego korzysta też odbiornik SMS.

### 2.29. Klient API z odświeżaniem tokenu w aplikacji (2026-12-12, P1-9)

- **Tokeny w kliencie, nie w ekranach:** wcześniej każdy ekran przekazywał token do wywołania, a 401 od razu wylogowywał. Teraz `api.js` trzyma tokeny, a ekrany tylko wywołują funkcje. Koniec sesji (odrzucony refresh token) zgłasza jedno wywołanie zwrotne, które wraca do logowania.
- **Kiedy odświeżać:** na minutę przed wygaśnięciem (czas z `expiresIn` przy logowaniu) i dodatkowo po 401 – telefon mógł spać, a zegar telefonu może się różnić od serwera. Ponowienie żądania po odświeżeniu jest tylko jedno, żeby nie zapętlić się przy błędzie serwera.
- **Jedno odświeżenie naraz:** ekran główny ładuje kontakty, słowa i profil równolegle; gdyby każde żądanie odświeżało samo, serwer zobaczyłby ten sam jednorazowy refresh token kilka razy i uznał to za kradzież (P1-8, §2.24). Wszystkie żądania czekają na jedną wspólną obietnicę odświeżenia.
- **SecureStore:** tokeny w Android Keystore, nie w zwykłej pamięci aplikacji – dostęp do pliku aplikacji (np. kopia zapasowa) nie daje tokenów.
- **Test na telefonie:** backend na komputerze, telefon przez `adb reverse tcp:8080`; access token skrócony do 2 minut, żeby w kilka minut zobaczyć odświeżenie w bazie (zużyty token z następcą).
- **Budowanie na Windows:** CMake nie obsługuje ścieżek dłuższych niż 260 znaków, a repo leży głęboko. Kolejność: `expo prebuild` i `gradlew generateCodegenArtifactsFromSchema` (wszystkie biblioteki) z prawdziwej ścieżki `C:\…`, potem `subst X:` na katalog repo i `gradlew app:assembleDebug` z `X:\mobilendroid`. Codegen z dysku `X:` nie działa („different roots”).

### 2.28. Nagłówki bezpieczeństwa i `/error` (2026-12-12, P2-5)

- **Po co nagłówki w API dla aplikacji mobilnej:** telefon ich nie potrzebuje, ale API jest dostępne też z przeglądarki (np. ktoś otworzy adres). `nosniff` blokuje interpretację JSON jako skryptu, `X-Frame-Options`/`frame-ancestors` – osadzanie w ramce (clickjacking), CSP `default-src 'none'` – ładowanie czegokolwiek, `Referrer-Policy` – wyciek adresu z parametrami. To tani zestaw z rekomendacji OWASP dla REST API.
- **HSTS tylko po HTTPS:** Spring Security wysyła go tylko na bezpiecznym połączeniu (RFC 6797 zabrania go po HTTP), więc lokalnie go nie widać; zadziała po wdrożeniu za TLS.
- **`/error`:** `permitAll` dla `/error` pozwalał każdemu wywołać stronę błędu bez tokenu (np. sondować serwer). Potrzebne jest tylko wewnętrzne przekierowanie kontenera na stronę błędu po wyjątku – dlatego dozwolony jest typ dyspozycji `ERROR`, a nie adres. Bez tego zalogowany użytkownik dostałby przy awarii 401 zamiast właściwego błędu (w trybie bezstanowym kontekst bezpieczeństwa nie przechodzi na przekierowanie).

### 2.27. Filtr JWT sprawdza konto, `userId` w tokenie (2026-12-12, P2-3)

- **Problem:** filtr ufał samemu podpisowi – token usuniętego (albo zablokowanego w przyszłości) konta działał do wygaśnięcia, a przy starym 24-godzinnym tokenie to była cała doba.
- **Rozwiązanie:** filtr przy każdym żądaniu sprawdza, czy użytkownik istnieje. Żeby to było tanie, subject tokenu to id (klucz główny), a zapytanie zwraca od razu `UserPrincipal` (projekcja JPQL `select new …`, bez ładowania encji). Koszt: jedno zapytanie po indeksie PK na żądanie – pomijalne wobec reszty obsługi żądania.
- **Kompromis bezstanowego JWT, który zostaje:** zmiana danych konta (np. rola) działa od razu, bo principal jest z bazy, a nie z tokenu; ale tokenu nie da się odwołać inaczej niż usuwając konto – do tego służy krótki czas życia (P1-8).
- **Zgodność:** `Principal.getName()` zwraca e-mail (z bazy, nie z tokenu), więc serwisy szukające użytkownika po e-mailu działają bez zmian. Przejście serwisów na `userId` z `UserPrincipal` to osobna, mechaniczna zmiana – odłożona (P3).
- **Stare tokeny** (subject = e-mail) są odrzucane: przy 15-minutowym tokenie i refresh tokenach aplikacja po prostu odświeży token.

### 2.26. Logowanie w stałym czasie i e-maile małymi literami (2026-12-12, P2-2, P2-4)

- **Atak czasowy:** komunikat błędu był ten sam dla złego hasła i nieznanego e-maila (P1-7), ale czas nie – BCrypt (koszt 12) liczył się tylko dla istniejącego konta, więc nieznany e-mail dostawał odpowiedź ok. 0,25 s szybciej. Po czasie dało się ustalić, które adresy mają konto (enumeracja kont). Teraz nieznany e-mail jest porównywany z hashem-atrapą liczonym przy starcie tym samym koderem (ten sam koszt). Test mierzy oba czasy; dokładny pomiar do pracy można zrobić na PostgreSQL.
- **Co zostaje:** rejestracja nadal mówi wprost „adres zajęty” (409) – bez tego użytkownik nie wiedziałby, czemu nie może założyć konta. Przy limicie prób (P2-1) masowe sprawdzanie tą drogą jest powolne.
- **E-maile:** „Jan@x.pl” i „jan@x.pl” były dwoma kontami, a logowanie zależało od wielkości liter (np. autokorekta telefonu zmienia pierwszą literę na wielką). Normalizacja w jednym miejscu (`Emails.normalize`) przy wejściu – w bazie jedna postać, więc zwykły indeks UNIQUE wystarczy.
- **Migracja ostrożna:** V14 nie łączy kont – gdyby istniały „Jan@x.pl” i „jan@x.pl”, oba zostają bez zmian (połączenie danych wymaga decyzji człowieka). Konto z wielkimi literami nie zaloguje się wtedy, dopóki adres nie zostanie poprawiony ręcznie.

### 2.25. Limit prób (2026-12-12, P2-1)

- **Algorytm:** kubełek tokenów (Bucket4j) – pozwala na krótki wybuch (np. kilka SMS-ów naraz z grupy) i równomiernie odnawia limit, zamiast resetować go co pełną minutę (okno stałe przepuszcza podwójną liczbę żądań na granicy okien).
- **Klucz:** logowanie, rejestracja i odświeżenie – adres IP (użytkownik nie jest jeszcze znany); zdarzenia – zalogowany użytkownik, bo kilka telefonów za jednym NAT-em (np. sieć komórkowa) ma ten sam adres.
- **Wartości:** logowanie 10/min spowalnia zgadywanie haseł ok. 100 razy w porównaniu z samym BCrypt (koszt 12, ok. 0,25 s); zdarzenia 120/min to zapas na zwykłe użycie telefonu, ale zatrzymuje zapętloną aplikację.
- **Pamięć w procesie, nie Redis:** jedna instancja serwera wystarczy na potrzeby pracy; przy kilku instancjach każda liczyłaby osobno (limit × liczba instancji). Bucket4j ma gotowe backendy (Redis, JDBC) – zmiana bez przepisywania filtra.
- **Ograniczenie:** limit logowania jest na IP, nie na konto – atak rozproszony z wielu adresów na jedno konto nie jest zatrzymany. Dodatkowy limit na e-mail wymagałby czytania treści żądania w filtrze; odłożone.
- **Pułapka:** filtr jako `@Component` Spring Boot rejestruje też w kontenerze servletów, przed Spring Security – nie znałby użytkownika, a `OncePerRequestFilter` pominąłby drugie wywołanie w łańcuchu Security. Dlatego filtr tworzy `SecurityConfig`.

### 2.24. Refresh tokeny z rotacją (2026-12-12, P1-8)

- **Dlaczego:** telefon wysyła zdarzenia w tle przez całą dobę. Access token ważny 24 h oznaczał albo przerwę w działaniu co dobę, albo trzymanie hasła w aplikacji. Długi access token jest też groźny – JWT nie da się odwołać przed wygaśnięciem.
- **Krótki JWT + długi refresh token:** access token (JWT, bez stanu na serwerze) żyje 15 min; refresh token (30 dni) jest w bazie, więc można go odwołać. To standard OAuth 2.0 (RFC 6749 §1.5, rotacja wg OAuth 2.0 Security BCP).
- **Refresh token losowy, nie JWT:** 256 bitów z `SecureRandom`, w bazie tylko skrót SHA-256 (jak hasło, ale bez soli i BCrypt – token ma pełną entropię, więc słownik nie pomoże, a SHA-256 jest szybki przy każdym odświeżeniu).
- **Rotacja i wykrywanie kradzieży:** każde odświeżenie zużywa token. Tokeny z jednego logowania tworzą rodzinę; użycie zużytego tokenu znaczy, że istnieją dwie kopie – serwer nie wie, która jest prawdziwa, więc unieważnia całą rodzinę. Unieważnienie musi przetrwać wyjątek 401, stąd `noRollbackFor` i brak zewnętrznej transakcji w `AuthServiceImpl.refresh` (inaczej rollback cofnąłby unieważnienie – pułapka podobna do §1.19).
- **Wyścig:** wiersz tokenu jest blokowany (`PESSIMISTIC_WRITE`), więc dwa równoczesne odświeżenia tym samym tokenem nie dadzą dwóch par – drugie zobaczy zużyty token i unieważni rodzinę. Koszt: aplikacja nie może odświeżać równolegle (np. dwa żądania naraz po 401) – musi mieć jedno odświeżenie naraz (do zrobienia w P1-9).
- **401 zamiast 403:** wcześniej brak tokenu dawał 403 (domyślne zachowanie Spring Security bez formularza logowania). 401 jest właściwy dla „nie wiem, kim jesteś” i jest sygnałem dla aplikacji, żeby odświeżyła token.
- **Wylogowanie** unieważnia rodzinę (to urządzenie), nie wszystkie sesje użytkownika. Access token działa do wygaśnięcia (do 15 min) – świadomy kompromis bezstanowego JWT.

### 2.23. Reguły powiadomień per poziom (2026-12-12, P1-6)

- **Reguła dla każdego poziomu, a nie „od poziomu”:** tabela z V1 miała `min_priority` (jedna reguła dla „od HIGH w górę”), a READAI §8.1 opisuje dźwięk, wibrację i DND osobno dla CRITICAL, HIGH, MEDIUM i LOW. Tabela była nieużywana, więc V12 tworzy ją od nowa z `UNIQUE (user_id, level)`.
- **Wartości domyślne w kodzie, w bazie tylko zmiany:** nowy użytkownik nie potrzebuje 4 wierszy, a zmiana wartości domyślnych (np. po badaniach z użytkownikami) nie wymaga migracji danych. `custom` w odpowiedzi mówi aplikacji, czy pokazać „przywróć domyślne”.
- **Wartości opisowe (ALARM, LOUD…), a nie pliki dźwięków:** serwer nie wie, jakie dźwięki są na telefonie; konkretny plik i wzorzec wibracji dobiera aplikacja.
- **Omijanie „Nie przeszkadzać” tylko dla CRITICAL i HIGH** – w serwisie (czytelny błąd 400) i w bazie (CHECK). Zwykła wiadomość budząca w nocy podważyłaby sens priorytetów.
- **Reguła w danych pusha:** kanały Androida mają dźwięk ustalany przy tworzeniu i użytkownik może go zmienić tylko w ustawieniach systemu, więc aplikacja potrzebuje reguły przy każdym powiadomieniu (np. wybiera wariant kanału). Szczegóły po stronie aplikacji – P1-12.

### 2.22. Ponawianie, DLQ i potwierdzenia publikacji (2026-12-12, P1-3)

- **Ponawianie w konsumencie, a nie przez ponowne wstawienie do kolejki:** `default-requeue-rejected=false` (od 2026-12-07) zatrzymało nieskończoną pętlę, ale każdy błąd od razu kończył się w DLQ – także chwilowy błąd FCM. Teraz konsument ponawia 3 razy z rosnącym odstępem (1 s, 2 s, 4 s – backoff wykładniczy, READAI §9), a dopiero potem odrzuca wiadomość, którą RabbitMQ przenosi do DLQ przez dead-letter exchange. Spring Boot 4 ma to wbudowane (`retry.max-retries`), bez spring-retry.
- **Koszt:** ponawianie blokuje wątek konsumenta na czas odstępów (do ok. 7 s). Kolejka CRITICAL ma 2–4 wątki, więc jedna zepsuta wiadomość nie zatrzymuje pozostałych. Wiadomości, których nie da się odczytać, też są ponawiane (nie odróżniamy ich od chwilowych błędów) – trafiają do DLQ po kilku sekundach, co jest akceptowalne.
- **DLQ jako „nieobsłużone”:** wiadomość w DLQ ma nagłówek `x-death` z kolejką i powodem; nic jej automatycznie nie ponawia. Przy przypomnieniach to nie problem – monitor i tak wyśle kolejne w następnym cyklu (READAI §9).
- **Potwierdzenia publikacji paczką:** Outbox czekał do 5 s na potwierdzenie każdego zdarzenia po kolei, trzymając blokady wierszy; przy wolnym brokerze 50 zdarzeń to ponad 4 minuty. Teraz wysyła całą paczkę, a potem czeka na wszystkie potwierdzenia łącznie do 5 s. Niepotwierdzone zostają w Outbox i idą w kolejnym przebiegu (at-least-once – możliwy duplikat, nie utrata).
- **Zwrot ≠ odrzucenie:** przy `mandatory` broker, który nie ma kolejki dla klucza, zwraca wiadomość, ale i tak wysyła potwierdzenie `ack`. Wcześniej taka wiadomość była oznaczana jako wysłana i znikała. Teraz publisher sprawdza `CorrelationData.getReturned()`.
- **Do pracy:** test na prawdziwym brokerze – zepsuta wiadomość wstrzyknięta przez API zarządzania RabbitMQ przeszła 3 ponowienia i trafiła do DLQ po ok. 12 s; dobry przykład do rozdziału o niezawodności.

### 2.21. Tokeny urządzeń i wysyłka FCM (2026-12-12, P1-5)

- **Tabela `user_devices`, token UNIQUE w całej tabeli:** token FCM należy do instalacji aplikacji, a nie do osoby. Gdy na tym samym telefonie zaloguje się inne konto, token przechodzi na nie – inaczej poprzedni użytkownik dostawałby pushe (z identyfikatorami) na cudzy telefon.
- **Kilka urządzeń na użytkownika:** push idzie na wszystkie (telefon i np. tablet).
- **Token w treści DELETE, a nie w adresie:** adresy żądań trafiają do logów serwerów i proxy, a token pozwala wysyłać pushe na dany telefon.
- **`FcmGateway` – cienka warstwa nad Firebase:** zwraca SENT / DRY_RUN / INVALID_TOKEN albo rzuca `FcmTemporaryException`. Logika (które tokeny usuwać, kiedy ponawiać) jest w `FcmNotificationService` i da się ją przetestować bez prawdziwego FCM (w testach `FcmGateway` jest zastąpiony).
- **Rozróżnienie błędów:** nieaktualny token (aplikacja odinstalowana – kody UNREGISTERED, INVALID_ARGUMENT, SENDER_ID_MISMATCH) jest usuwany od razu, bo ponawianie nic nie da. Chwilowy błąd (sieć, limit, niedostępność FCM) jest rzucany dalej, żeby kolejka ponowiła wiadomość (P1-3) – ale dopiero po próbie wysłania na pozostałe urządzenia, żeby awaria jednego nie blokowała drugiego.
- **Koszt ponowienia:** wiadomość ponowiona po chwilowym błędzie trafi drugi raz na urządzenia, na które już dotarła. Duplikat pusha jest mniej szkodliwy niż jego brak; aplikacja może je rozpoznać po `messageId` / `reminderId`.
- **Kanał w danych (`channelId`):** przy wiadomości z samymi danymi kanał wybiera aplikacja przy wyświetlaniu, więc serwer go podpowiada. Ustawienia kanałów (dźwięk, wibracja, DND) – P1-6 i P1-12.
- **Bez prawdziwego klucza Firebase** (`firebase-service-account.json`) wysyłka działa w trybie symulacji z wpisem w logu – pełna ścieżka do sprawdzenia z telefonem.

### 2.20. Push bez treści: jeden PushPayload (2026-12-12, P1-4, P2-7)

- **Problem:** payload był sklejany przez `String.format` (podatne na błędy przy cudzysłowach), przypomnienie miało inny kształt niż zdarzenie, a konsument szukał pól `sender` i `content`, których od P0-6 nie ma – stąd zawsze „Nieznany”. Do tego log `FCM DRY-RUN` wypisywał treść SMS-a.
- **Decyzja:** rekord `PushPayload` z polem `kind` (EVENT / REMINDER) i `@JsonInclude(NON_NULL)`. Ten sam typ zapisuje Outbox i czyta konsument, więc format jest w jednym miejscu.
- **Prywatność jako właściwość danych, a nie dyscyplina w logach:** skoro w payloadzie nie ma nadawcy ani treści, to nie trafią do brokera, do Google (FCM) ani do logów – niezależnie od tego, kto i gdzie coś zaloguje. `toLogString()` daje opis z samymi identyfikatorami. Test przechwytuje wyjście aplikacji i sprawdza, że treść i numer się w nim nie pojawiają.
- **FCM: wiadomość z samymi danymi (`data`), bez `notification`:** tytuł „Wiadomość od: Babcia” i treść SMS-a w `notification` szłyby przez serwery Google. Aplikacja dostaje identyfikator i poziom, pobiera szczegóły z API i sama buduje tekst (READAI §8.2). Priorytet FCM „high” dla CRITICAL/HIGH, bo tylko on budzi telefon w trybie Doze.
- **Koszt:** bez internetu aplikacja nie pokaże nadawcy z pusha – ale bez internetu push i tak nie dotrze; ten przypadek pokrywa lokalny alarm (READAI §8.6).

### 2.19. SMS-y operatora o nieodebranym połączeniu (2026-12-12, P1-14)

- **Problem (SPIKE, notatki §1.2):** po nieodebranym połączeniu operator wysłał 2 SMS-y „Numer … dzwonil do Ciebie … ale nie nagral wiadomosci” z numerem dzwoniącego jako nadawcą. Dla serwera to były zwykłe SMS-y od babci, więc jedno połączenie dawało 3 zdarzenia CRITICAL, 3 pushe i liczniki „2 wiadomości i 1 połączenie”.
- **Rozpoznawanie – dwa warunki naraz:** zwrot operatora (po normalizacji jak przy słowach kluczowych, więc „dzwonił”/„dzwonil” to to samo) **i** numer nadawcy w treści. Sam zwrot nie wystarcza: babcia może napisać „dzwoniłam do ciebie, POMOCY” i wtedy straciłaby słowa kluczowe. Operator podaje numer dzwoniącego, a bliska osoba zwykle nie wpisuje własnego numeru. Sprawdzamy numer krajowy (bez +48), bo tak zapisuje go operator.
- **SMS operatora = nieodebrane połączenie, bez słów kluczowych:** treść to szablon operatora, a nie słowa nadawcy. Gdy telefon był wyłączony albo poza zasięgiem, SMS operatora jest jedynym śladem połączenia – dlatego bez zapisanego połączenia sam liczy się jako nieodebrane (licznik połączeń w przypomnieniu, a nie wiadomości).
- **Łączenie „pierwszy wygrywa”, w obu kierunkach:** telefon może zgłosić SMS przed połączeniem (połączenie zgłaszane jest po rozłączeniu i odczycie rejestru). Pierwsze przyjęte zdarzenie reprezentuje połączenie, a kolejne w oknie ±2 min od tego samego numeru dostają `MERGED`: są w historii, ale bez priorytetu, pusha i przypomnienia. Odpowiedź dla telefonu zawiera priorytet zdarzenia, do którego dołączono, bo telefon potrzebuje potwierdzenia priorytetu do lokalnego alarmu (READAI §8.6).
- **Dwa prawdziwe połączenia nie są łączone:** babcia, która dzwoni dwa razy w ciągu minuty, to ważna informacja („2 nieodebrane”). Połączenie łączy się tylko z SMS-em operatora.
- **Ograniczenia (do pracy):** lista zwrotów obejmuje treść zaobserwowaną w teście i typowe warianty; inni operatorzy mogą pisać inaczej – lista jest w jednym miejscu (`MissedCallNotices`) i łatwo ją rozszerzyć. Dwa zdarzenia o tym samym połączeniu przyjęte w tej samej milisekundzie mogą się nie połączyć (żadne nie widzi drugiego przed zapisem) – skutkiem jest jeden nadmiarowy push, a nie utrata zdarzenia.

### 2.18. Przypomnienia: model i działanie (2026-12-12, P1-2)

- **Przypomnienie na osobę, nie na zdarzenie (READAI §8.4):** tabela `reminders` z kluczem osoby (`person_key`) – numer kontaktu w E.164, a dla nieznanego nadawcy jego numer w E.164 albo surowy napis. Dzięki temu „600 200 300”, „+48600200300” i „0048600200300” to ta sama osoba. Częściowy indeks `UNIQUE (user_id, person_key) WHERE status = 'OPEN'` pilnuje w bazie, że otwarte jest najwyżej jedno; zamknięte zostają jako historia.
- **Stara tabela `interaction_sla_records` (V1) usunięta:** nigdy nie miała encji ani kodu i zakładała rekord na każde zdarzenie, czyli 6 równoległych serii przypomnień dla 5 SMS-ów i 1 połączenia babci.
- **Poziom = najwyższy z grupy:** HIGH może wzrosnąć do CRITICAL, ale nie odwrotnie. Termin następnego przypomnienia liczony od ostatniego zdarzenia, bo samo zdarzenie właśnie dało powiadomienie.
- **Tylko CRITICAL/HIGH dołączają do przypomnienia.** Zwykła wiadomość MEDIUM od tej samej osoby nie zmienia liczników – to świadome uproszczenie.
- **Krok potoku `ReminderStep` (60) i jedna transakcja na cały potok:** zdarzenie, wpis Outbox i przypomnienie zapisują się razem albo wcale. Wcześniej transakcja obejmowała tylko krok Outbox.
- **Monitor przez Outbox:** push z przypomnieniem idzie tą samą drogą co pierwsze powiadomienie (Outbox → RabbitMQ → FCM), więc dostaje te same gwarancje (potwierdzenia brokera, DLQ). Stan jest w bazie – przetrwa restart serwera i nie zależy od tego, czy Android (np. MIUI) zamknął aplikację. To główny argument za przypomnieniami po stronie serwera (READAI §5).
- **Współbieżność:** trzy miejsca zmieniają przypomnienie: nowe zdarzenie, monitor i odpowiedź użytkownika. Wszystkie biorą wiersz z blokadą `PESSIMISTIC_WRITE`, więc zmiany idą po kolei; monitor używa SKIP LOCKED (kilka instancji serwera nie wyśle tego samego przypomnienia dwa razy). `@Version` to dodatkowe zabezpieczenie – konflikt daje 409.
- **Automatyczne zamykanie tylko połączeniem „po”:** połączenie wcześniejsze niż pierwsze zdarzenie przypomnienia go nie zamyka, bo telefon może zgłosić zdarzenia w innej kolejności, niż się wydarzyły.
- **Odpowiedź na zamknięte przypomnienie = 200 bez zmian:** użytkownik może kliknąć w stare powiadomienie; błąd byłby mylący.
- **Czas wstrzykiwany (`Clock`), a monitor przyjmuje „teraz” jako parametr:** testy sprawdzają rytm 5/30 min i limit 12 h bez czekania.
- **Do pracy:** schemat stanów przypomnienia (OPEN → ACKNOWLEDGED / CALLED_BACK / AUTO_CLOSED / EXPIRED) i diagram sekwencji „zdarzenie → przypomnienie → monitor → Outbox → push”.

### 2.17. Kody błędów API: własne wyjątki zamiast IllegalArgumentException (2026-12-12, P1-7)

- **Problem:** serwisy rzucały `IllegalArgumentException` przy braku rekordu, duplikacie i złym logowaniu, więc wszystko dawało 400. Klient nie mógł odróżnić „popraw dane” od „tego już nie ma” czy „to już istnieje”.
- **Decyzja:** trzy wyjątki w `common.exception`, niezależne od Springa (warstwa aplikacji nie zna HTTP), a zamiana na kody tylko w `ApiExceptionHandler`:
  - `NotFoundException` → 404,
  - `ConflictException(field, message)` → 409 z `fields`, żeby aplikacja pokazała błąd pod polem formularza (tak jak 400),
  - `InvalidCredentialsException` → 401.
- **Cudzy rekord = 404, nie 403:** usunięcie kontaktu innego użytkownika daje ten sam kod i komunikat co nieistniejący identyfikator. 403 zdradzałoby, że rekord istnieje (ochrona przed IDOR, OWASP API1). Dlatego komunikat „Nie znaleziono kontaktu lub brak uprawnień” został skrócony do „Nie znaleziono kontaktu”.
- **Logowanie = 401 z jednym komunikatem** dla złego e-maila i złego hasła – nie da się sprawdzić, czy konto istnieje (enumeracja kont).
- **UNIQUE w bazie → 409:** sprawdzenie duplikatu w serwisie nie chroni przed dwoma równoczesnymi zapisami; drugi zatrzymuje ograniczenie UNIQUE (V5/V6) i `DataIntegrityViolationException`. Wcześniej to dawało 500.
- **Duplikat numeru zmienił kod z 400 na 409**, a słowo bez liter dalej daje 400 – to różne sytuacje: dane są poprawne, ale kolidują z istniejącymi, vs dane są złe.
- **Aplikacja mobilna:** `api.js` pokazuje `message` i `fields` dla każdego kodu błędu, więc nie wymagała zmian.
- **Do pracy:** tabela kodów z API.md nadaje się do rozdziału o API; uzasadnienie 404 zamiast 403 – do części o bezpieczeństwie.

### 2.16. Słowa kluczowe od nieznanych numerów i testy scenariuszy (2026-12-12, P0-7)

- **Decyzja (READAI §7.2):** dla numeru spoza kontaktów słowa kluczowe domyślnie nie działają. Powód: spam i wyłudzenia często zawierają słowa typu „pilne”, a nieznany nadawca nie ma żadnej wiarygodności. Użytkownik, który woli czułość niż spokój, może to włączyć.
- **NONE ≠ nieznany numer:** obie sytuacje dają 0 punktów za nadawcę, ale kontakt NONE to osoba, którą użytkownik zna – dla niej słowa działają zawsze („jej zwykłe wiadomości mnie nie interesują, ale »POMOCY« tak”). Numer zastrzeżony jest traktowany jak nieznany.
- **Gdzie decyzja:** w `KeywordAnalysisStep`, a nie w strategii punktacji – przy wyłączonej opcji słowa po prostu nie są dopasowywane. Dzięki temu `matchedKeywords` w kontekście opisuje, co faktycznie wpłynęło na wynik (przyda się w historii zdarzeń). Krok korzysta z tego, że kontakt jest szukany wcześniej (kolejność 20 < 30).
- **Ustawienie w osobnym endpoincie** `PUT /users/me/settings` zamiast w `PUT /users/me`: zmiana przełącznika w aplikacji nie musi przesyłać numeru telefonu, a każde żądanie ma jedną odpowiedzialność.
- **Migracja V8:** `DEFAULT FALSE` także dla istniejących kont – wybór bezpieczniejszego zachowania bez pytania użytkownika.
- **Testy S1–S8 1:1:** `PriorityScenariosTest` sprawdza każdy scenariusz z READAI §3 przez HTTP z prawdziwym tokenem (token → potok → odpowiedź), z nazwami testów odpowiadającymi numerom scenariuszy. Przypomnienia z oczekiwanych wyników (S1, S2, S5, S6) są poza zakresem – sprawdzany jest poziom priorytetu.
- **Do pracy:** rozdział z weryfikacją – tabela S1–S8 z oczekiwanym i otrzymanym wynikiem; raport testów Gradle jako dowód.

### 2.15. Dopasowanie słów kluczowych: początek wyrazu (2026-12-12, P0-8)

- **Wcześniej:** `content.contains(keyword)` – „pilne” pasowało do „niepilne”, „pomoz” nie pasowało do „pomóż”, a „POMOCY!!!” działało tylko przypadkiem.
- **Normalizacja:** małe litery według `Locale pl`, „ł”→„l”, NFD i usunięcie znaków łączących (`\p{M}`). Ta sama funkcja dla treści SMS-a i słowa kluczowego, więc obie strony zawsze mają tę samą postać.
- **Wyrazy:** podział po wszystkim, co nie jest literą ani cyfrą (`[^\p{L}\p{N}]+`) – interpunkcja, emoji i spacje to separatory.
- **Odmiana – decyzja:** READAI §7.3 dawał dwie drogi: kilka form wpisywanych przez użytkownika albo dopasowanie po początku słowa. Wybrane **dopasowanie po początku wyrazu, domyślnie dla każdego słowa**:
  - zakotwiczenie na początku wyrazu załatwia „pilne” ≠ „niepilne”;
  - polska odmiana jest głównie końcówkowa: „pomoc” → „pomocy”, „pomocą”; „pilne” → „pilnego”; „szpital” → „szpitalu”;
  - tańszy fałszywy alarm (np. „tata” w „tatar”) zgodnie z zasadą z §2.2;
  - jedna reguła do wyjaśnienia w UI („słowo pasuje do początku wyrazu”), bez składni z gwiazdką.
  Formy ze zmianą tematu („pomoc” / „pomóż”, „wypadek” / „wypadku”) użytkownik dodaje jako osobne słowa – albo wpisuje wspólny początek („wypad”).
- **Liczby:** dopasowanie tylko całego wyrazu – „112” nie może pasować do „1120”, a liczby się nie odmieniają.
- **Frazy:** „nie żyje” pasuje tylko do kolejnych wyrazów, więc „nie, on żyje” nie wywołuje alarmu.
- **Duplikaty:** porównywane po normalizacji, bo „pomoz” i „pomóż” działają identycznie. Słowo zapisane jest tak, jak je wpisano (z ogonkami) – do wyświetlania.
- **Wydajność:** treść SMS-a normalizowana raz na zdarzenie; słów kluczowych jest kilka–kilkanaście na użytkownika, więc dopasowanie liniowe wystarcza.
- **Do pracy:** rozdział o algorytmie – tabela przypadków z `KeywordMatcherTest` (pasuje / nie pasuje) jako dowód działania reguł; dyskusja kompromisu precyzja / czułość.

### 2.3. Lokalny alarm bez internetu (2026-11-30)

- SMS i połączenie docierają do telefonu bez internetu, ale alarm nadaje serwer – system zawiódłby dokładnie wtedy, gdy jest potrzebny. Telefon trzyma lokalną listę numerów CRITICAL i sam alarmuje, gdy serwer nie potwierdzi zdarzenia w ~10 s; po powrocie sieci przekazuje zdarzenie z tym samym `eventId` (brak duplikatu).
- Świadome uproszczenie: lokalnie bez słów kluczowych (READAI §8.6).

### 2.14. Model zdarzenia i idempotencja po `eventId` (2026-12-09, P0-6)

- **Kształt:** według READAI §6 – `eventId`, `type`, `sender`, `content`, `occurredAt`. Endpoint zmieniony z `/ingestion/messages` na `/ingestion/events`, bo przyjmuje też połączenia; aplikacja mobilna jeszcze go nie używała, więc bez okresu przejściowego.
- **Typy jako enum z zachowaniem:** `EventType` ma flagi `classified` (SMS, MISSED_CALL) i `hasContent` (tylko SMS). Kroki potoku pytają typ, zamiast porównywać nazwy – dodanie typu nie wymaga zmian w krokach. ANSWERED_CALL i OUTGOING_CALL są zapisywane bez priorytetu i bez wpisu Outbox; posłużą do automatycznego zamykania przypomnień (READAI §8).
- **Idempotencja:** `eventId` nadaje telefon, bo to on ponawia wysyłkę (brak sieci, brak odpowiedzi serwera, lokalny alarm z READAI §8.6). Dwie warstwy:
  1. `EventIngestionService` sprawdza, czy zdarzenie już jest, i zwraca jego pierwotny wynik ze statusem `DUPLICATE` (200, nie błąd – telefon traktuje to jako potwierdzenie);
  2. `UNIQUE (recipient_user_id, event_id)` w bazie zatrzymuje dwie równoczesne wysyłki, które obie minęły sprawdzenie. `saveAndFlush` sprawia, że naruszenie wychodzi w kroku potoku jako `DataIntegrityViolationException`, a nie przy commicie; serwis łapie je i zwraca `DUPLICATE`.
- **Dlaczego UNIQUE per użytkownik, a nie globalnie:** `eventId` pochodzi od klienta. Globalny klucz pozwoliłby jednemu użytkownikowi „zająć” identyfikator i zablokować zdarzenie innego (test `sameEventIdFromAnotherUserIsNotADuplicate`).
- **Wynik zapisany przy zdarzeniu:** nowa kolumna `priority_score`, żeby odpowiedź na duplikat była identyczna z pierwszą, a historia pokazywała punkty.
- **Prywatność (READAI §10):** payload Outbox ma `messageId`, `eventId`, `recipientUserId`, `type`, `priority`, `score` – bez nadawcy i treści SMS-a. Treść aplikacja pobierze po uwierzytelnieniu. Wcześniej rozważane dopisanie nadawcy i treści do payloadu odrzucone jako sprzeczne z READAI.
- **Migracja V7:** stare wiersze to SMS-y bez `eventId` z telefonu – dostają `gen_random_uuid()`, typ `SMS` i `occurred_at = created_at`; dopiero potem `NOT NULL`. Sprawdzone na PostgreSQL na bazie z istniejącym SMS-em.
- **Długi SMS:** obcinany do 2000 znaków w `SanitizationStep` (READAI §9), zarówno treść surowa, jak i oczyszczona – baza nie przyjmie dowolnie dużego tekstu.
- **Do pracy:** rozdział o niezawodności – idempotentne API jako warunek bezpiecznych ponowień (at-least-once po stronie telefonu, exactly-once w efekcie po stronie serwera).

### 2.13. Odbiorca zdarzenia wyłącznie z tokena (2026-12-09, P0-3)

- **Luka:** `POST /api/v1/ingestion/messages` przyjmował `recipientUserId` w JSON-ie. Każdy zalogowany użytkownik mógł więc wstrzyknąć wiadomość – a przez to alarm CRITICAL – na telefon innej osoby, znając tylko jej UUID. To klasyczny błąd typu *Broken Object Level Authorization* (OWASP API1) – ten sam rodzaj, przed którym CRUD kontaktów i słów był chroniony od początku.
- **Rozwiązanie:** odbiorcą jest zawsze właściciel tokena: kontroler bierze e-mail z `Principal` (ustawiony przez filtr JWT), szuka użytkownika i przekazuje jego id do potoku. Pole zniknęło z `IncomingMessageCommand`, więc nie ma kodu, który mógłby go przypadkiem użyć.
- **Zgodność wstecz:** Spring Boot domyślnie wyłącza `FAIL_ON_UNKNOWN_PROPERTIES`, więc starszy klient wysyłający `recipientUserId` dostaje 200, a pole jest po prostu ignorowane. Test sprawdza dokładnie ten przypadek (token A + id B w JSON-ie → wiadomość u A).
- **Dlaczego test przez HTTP, a nie jednostkowy:** luka leżała na styku żądania, filtra JWT i kontrolera. `IngestionControllerTest` używa `@SpringBootTest` + `@AutoConfigureMockMvc` (w Boot 4 pakiet `org.springframework.boot.webmvc.test.autoconfigure`), z prawdziwym tokenem z `JwtService`; `OutboxEventPublisher` jest zamockowany, żeby test nie łączył się z RabbitMQ.
- **Do pracy:** rozdział o bezpieczeństwie – przykład luki autoryzacji na poziomie obiektu, jej naprawy i testu regresyjnego.

### 2.12. Numery telefonów w E.164 (2026-12-09, P0-5)

- **Problem:** ten sam numer przychodzi w różnych postaciach: w kontaktach „600 100 300”, w SMS-ie „+48600100300”, czasem „0048…”. Porównanie napisów nie dopasuje nadawcy do kontaktu, więc babcia z rolą CRITICAL byłaby „nieznanym numerem” (0 pkt).
- **Rozwiązanie:** każdy numer zapisywany i wyszukiwany w formacie E.164 (`+48600100300`) przez bibliotekę Google libphonenumber. Jedna funkcja (`PhoneNumbers.toE164`) służy do zapisu kontaktu, numeru konta, dopasowania nadawcy (`ContactMatcher`) i migracji danych, więc wszystkie miejsca liczą to samo.
- Numer bez prefiksu kraju = polski. Sprawdzamy tylko, czy numer jest *możliwy* (długość), a nie czy jest *przydzielony*: zbyt surowa walidacja odrzuciłaby nowy zakres numerów, a skutkiem byłby kontakt, którego nie da się dodać.
- Nadawca z literami („Orange”, „mBank”) albo krótki numer usługi nie jest numerem, więc nie pasuje do żadnego kontaktu. Bez tej reguły biblioteka zamieniłaby litery na cyfry jak na klawiaturze telefonu.
- **Migracja danych w Javie (V5), nie w SQL:** formatów numerów nie da się rzetelnie rozpoznać wyrażeniami w SQL, a migracja w Javie używa tej samej funkcji co aplikacja. Po normalizacji mogą powstać duplikaty („600100300” i „+48 600 100 300”). Zostaje kontakt z najmocniejszą rolą, przy remisie najstarszy, bo pomyłka w drugą stronę osłabiłaby alarm. Dopiero potem V6 zakłada `UNIQUE (user_id, phone_number)`. Logika scalania (`plan`) jest czystą funkcją z testami.
- Błąd numeru i duplikat zwracają `fields.phoneNumber` (`InvalidFieldException`), więc aplikacja pokazuje komunikat pod polem.
- **Do pracy:** rozdział o modelu danych; przykład, dlaczego normalizacja jest warunkiem poprawnej klasyfikacji (scenariusz S1 nie działa bez niej).

### 2.11. Druga wersja wyglądu: fiolet, biel, złoto (2026-12-07)

- Pierwsza wersja (papier, zieleń, terakota, szeryf) wyglądała staroświecko. Nowa: tło royal purple `#3A1A78`, biały tekst, akcent sun gold `#FFC23D`, bez gradientów i cieni.
- **Poziomy bez tęczy:** zamiast pięciu kolorów (czerwień, bursztyn, oliwka…) jedna skala jasności w dwóch barwach – złote wypełnienie, złoty kontur, biały kontur, przygaszony, prawie niewidoczny. Ważność czyta się z „głośności” elementu, a interfejs nie zamienia się w kolorowankę.
- **Font Bricolage Grotesque** (OFL) zamiast systemowego: wyrazisty, a nie z listy domyślnych (Inter, Geist, Space Grotesk). Wbudowany przez plugin `expo-font` w `app.json` (definicja rodziny z grubościami), więc nie ma ładowania w czasie działania ani migania tekstu przy starcie. Koszt: każda zmiana fontu wymaga nowego buildu APK.
- **Podpowiedzi zamiast jednego przykładu:** karta „Jak to działa” krąży po przykładach zbudowanych z danych użytkownika i po ogólnych skutkach ustawień, z płynnym przejściem (`Animated`, natywny sterownik). Uczy modelu priorytetów bez ekranu pomocy.
- **Do pracy:** rozdział o interfejsie – uzasadnienie kodowania poziomu intensywnością zamiast barwą (czytelność, dostępność dla osób z zaburzeniami widzenia barw).

### 2.10. Numer telefonu właściciela konta (2026-12-07)

- Aplikacja operuje na numerach (SMS-y, połączenia), więc użytkownika identyfikuje w interfejsie jego numer, nie mail. Mail zostaje loginem.
- Rejestracja wymaga `phoneNumber` z tą samą walidacją co kontakty. Migracja V4 dodaje `users.phone_number` jako kolumnę dopuszczającą NULL: konta sprzed migracji nie mają numeru i uzupełniają go przez `PUT /api/v1/users/me`.
- Numer nie trafia do tokena JWT, tylko do `GET /api/v1/users/me`, bo inaczej po zmianie numeru stary token pokazywałby stary numer aż do wygaśnięcia.
- Do zrobienia razem z P0-5: normalizacja do E.164 także dla numeru konta.

### 2.9. Aplikacja mobilna: konfiguracja jako pierwszy krok, bez bibliotek nawigacji (2026-12-07)

- Po rejestracji użytkownik przechodzi **kontakty → słowa alarmowe → panel**. System bez ról i słów nic nie robi, więc konfiguracja jest częścią wejścia do aplikacji, a nie ukrytą zakładką.
- Role i poziomy są pokazywane z opisem **skutku** („każdy SMS to alarm, przypomnienia aż zareagujesz”), a nie z liczbą punktów. Punktacja zostaje na serwerze.
- Nawigacja to stan w `App.js` (faza + zakładka) zamiast `react-navigation`/`expo-router`: cztery ekrany nie uzasadniają dodatkowej zależności natywnej.
- Token JWT w `expo-secure-store` (Android Keystore), nie w `AsyncStorage`.
- Wygląd: paleta „papier i atrament” z akcentem terakoty, szeryf + monospace, bez ikon i gradientów; kolory poziomów spójne w całej aplikacji. Szczegóły w `docs/FRONTEND.md`.
- **Do pracy:** rozdział o interfejsie – uzasadnienie, że konfiguracja priorytetów wynika z modelu (rola = poziom zwykłej wiadomości).

### 2.7. Poziomy słów kluczowych i „najsilniejsze słowo” (2026-12-07)

- Było: waga 1–5, w punktacji mnożona ×10 i **sumowana** – trzy słowa o wadze 5 dawały 150 pkt, więcej niż jakakolwiek rola. Spam „pilne pilne pomocy” od obcej osoby przebiłby wiadomość od babci.
- Jest: użytkownik wybiera poziom (MEDIUM / HIGH / HIGHEST = 25 / 40 / 55), a `KeywordMatchStrategy` bierze **maksimum** z dopasowanych słów. Punkty są w kolumnie `weight`, więc schemat się nie zmienia; migracja V3 przelicza stare wagi i dodaje CHECK.
- API przyjmuje poziom (`level`), a nie liczbę – aplikacja nie musi znać punktacji, a zmiana kalibracji nie wymaga zmian we frontendzie.

### 2.8. Czytelne błędy API (2026-12-07)

- Bez obsługi wyjątków każdy błąd walidacji czy duplikat kończył się kodem 500, a przez zabezpieczenia Spring Security często 403 – aplikacja nie mogła powiedzieć użytkownikowi, co poszło nie tak.
- `ApiExceptionHandler` (`@RestControllerAdvice`) zwraca `{"message": ..., "fields": {...}}` z kodem 400; komunikaty z adnotacji walidacyjnych idą prosto na ekran.
- Uproszczenie do poprawy (P1-7): brak rozróżnienia 404 / 409.

### 2.6. Role kontaktów według poziomu, punkty w konfiguracji (2026-12-05, F1)

- Stare role opisywały **relację** (FAMILY, MANAGEMENT, CLIENT, STANDARD), co nie mówi, jak ważna jest wiadomość: rodzina bywa mniej pilna niż przełożony i odwrotnie. Nowe role opisują **poziom** (NONE–CRITICAL) – użytkownik wprost decyduje, jak traktować zwykłą wiadomość od tej osoby.
- Punkty nie są wpisane w `switch`, tylko w `PriorityScoringProperties` (`@ConfigurationProperties`), z wartościami domyślnymi w kodzie. Można je zmienić w `application.properties` bez rekompilacji – ważne, bo kalibracja (READAI §7.2) może się jeszcze zmienić, a znaczenie NONE jest tymczasowe.
- Migracja danych (V2): stare role mapowane na najbliższy poziom według dawnych punktów (FAMILY 45 → HIGH, MANAGEMENT 40 i CLIENT 25 → MEDIUM, STANDARD 10 → LOW). **Nikt nie dostaje automatycznie CRITICAL** – ta rola uruchamia natarczywe przypomnienia, więc użytkownik powinien nadać ją świadomie. Dodano `CHECK` na dozwolone wartości, żeby baza nie przyjęła roli spoza enuma.
- **Do pracy:** przykład ewolucji schematu przez Flyway z migracją danych, nie tylko struktury.

### 2.4. Sekret JWT bez wartości domyślnej, fail-fast (2026-12-05, P0-4)

- Wcześniej sekret miał wartość domyślną w kodzie – każdy z dostępem do repozytorium mógł podrobić token dowolnego użytkownika.
- Teraz sekret tylko ze zmiennej `JWT_SECRET`; brak albo mniej niż 32 bajty (wymóg HS256) = aplikacja **nie startuje** z czytelnym komunikatem. Lepszy błąd przy starcie niż działanie z kluczem znanym publicznie.
- Długość liczona w bajtach UTF-8, nie w znakach (`"ż".repeat(16)` = 32 B). Klucz budowany raz w konstruktorze.
- `isTokenValid` łapie tylko `JwtException` i `IllegalArgumentException` – inne błędy nie są maskowane jako „token nieważny”.
- Testy: `JwtServiceTest` (7 przypadków).

### 2.5. Organizacja repozytorium (2026-12-05)

- Aplikacja mobilna była osobnym repozytorium git zagnieżdżonym w projekcie (wskaźnik gitlink bez `.gitmodules`) – zmiany w niej nie trafiały do głównego repo. Połączono: `mobile/` jest zwykłym folderem.
- Zasada pracy: jedno zadanie = jeden branch + PR.

---

## 3. Najważniejsze fragmenty kodu

| Fragment | Plik | Dlaczego ważny |
|---|---|---|
| Potok przetwarzania (Chain of Responsibility) | `backend/…/application/pipeline/` | kroki sortowane po `getOrder()`: sanityzacja → kontakt → słowa → punktacja → zapis; łatwo dodać krok |
| Ocena priorytetu (Strategy) | `backend/…/application/strategy/` | strategie sumowane w `PriorityEvaluator`; reguły punktacji wymienne bez zmiany potoku |
| Transactional Outbox + `FOR UPDATE SKIP LOCKED` | `pipeline/step/OutboxPersistenceStep.java`, `OutboxEventJpaRepository` | wiadomość i zdarzenie w jednej transakcji; bezpieczne pobieranie przy wielu instancjach |
| Sekret JWT | `backend/…/infrastructure/security/JwtService.java` | patrz 2.4 |
| Punkty za role w konfiguracji | `backend/…/config/PriorityScoringProperties.java`, `ContactRoleStrategy` | patrz 2.6 |
| Klient API i obsługa sesji | `mobile/src/api.js`, `mobile/src/session.js`, `mobile/App.js` (`guard`) | jedno miejsce na błędy `{message, fields}`; wygaśnięty token = wylogowanie |
| Wybór roli z opisem skutku | `mobile/src/catalog.js`, `mobile/src/ui.js` (`Choice`) | patrz 2.9 |
| Migracja ról z danymi | `backend/src/main/resources/db/migration/V2__contact_roles_by_level.sql` | patrz 2.6 |
| Moduł natywny Expo | `mobile/modules/callback-sensors/` | Kotlin DSL Expo Modules (`Name`, `Events`, `Function`), autolinking lokalnego modułu, zdarzenia do JS przez `sendEvent` |
| Wykrywanie połączeń bez działającej aplikacji | `CallbackScreeningService.kt` | rola Call Screening – system sam uruchamia aplikację; przepuszcza połączenie bez zmian |
| Odbiór SMS-ów | `SmsReceiver.kt` | sklejanie części wiadomości wieloczęściowej po nadawcy |
