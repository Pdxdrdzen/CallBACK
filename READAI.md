# READAI – jak rozumiem system CallBACK

Ten plik opisuje, jak według mnie (Claude) ma działać CallBACK. Jest umową między nami:

- **Ty** czytasz go i poprawiasz wszystko, co ma działać inaczej. Twoja wersja jest wiążąca.
- **Ja** sprawdzam go przed każdą większą zmianą w kodzie i pilnuję, żeby implementacja była z nim zgodna. Jeśli kod musi od niego odejść, najpierw pytam i aktualizuję ten plik.

Oznaczenia:
- **[ustalone]** – potwierdziłeś to w rozmowie.
- **[propozycja]** – mój pomysł do zaakceptowania albo zmiany.
- **[pytanie]** – nie wiem, jak ma być. Odpowiedz w pliku albo w rozmowie.

Ostatnia aktualizacja: 2026-11-30.

---

## 1. Problem

Telefon traktuje każdą wiadomość i każde połączenie tak samo. Ważne zdarzenie, np. SMS od chorej babci albo „POMOCY” od rodziców, wygląda identycznie jak setki zwykłych powiadomień. Łatwo je przeoczyć, zwłaszcza w trybie wyciszenia, w pracy albo w nocy. Kiedy już się je przeoczy, nic o nim nie przypomina.

## 2. Rozwiązanie w jednym akapicie

CallBACK przechwytuje na telefonie z Androidem przychodzące SMS-y i połączenia. Wysyła je na serwer, który nadaje każdemu zdarzeniu priorytet na podstawie dwóch rzeczy: kim jest nadawca (rola kontaktu ustawiona przez użytkownika) i co napisał (słowa alarmowe zdefiniowane przez użytkownika). Od priorytetu zależy sposób powiadomienia (dźwięk, wzorzec wibracji, omijanie wyciszenia) oraz to, czy system będzie przypominał o reakcji, aż użytkownik ją potwierdzi.

## 3. Scenariusze wzorcowe [ustalone]

Te scenariusze są punktem odniesienia. Każda zmiana w logice priorytetów musi je spełniać, a testy klasyfikacji powinny je sprawdzać 1:1.

| # | Sytuacja | Oczekiwany wynik |
|---|---|---|
| S1 | Babcia (rola CRITICAL) pisze „ok” | CRITICAL, przypomnienia aż do potwierdzenia |
| S2 | Babcia dzwoni, użytkownik nie odbiera | CRITICAL, przypomnienia „oddzwoń”, z czasem od połączenia |
| S3 | Babcia dzwoni, użytkownik odbiera | brak przypomnienia |
| S4 | Rodzice (rola MEDIUM) piszą „kupisz chleb?” | zwykłe powiadomienie, bez przypomnień |
| S5 | Rodzice piszą „POMOCY” | CRITICAL, przypomnienia aż do potwierdzenia |
| S6 | Słabo znana osoba (rola LOW) pisze „POMOCY” | HIGH, przypomnienia rzadsze niż przy CRITICAL |
| S7 | Nieznany numer pisze „POMOCY” (opcja wyłączona, domyślnie) | słowa kluczowe nie działają, zwykłe powiadomienie |
| S8 | Nieznany numer pisze „POMOCY” (opcja włączona) | podwyższony priorytet według punktacji |

## 4. Zakres

**W zakresie:**
- odbiór SMS-ów (nadawca i treść) i połączeń (kto, odebrane albo nieodebrane) na Androidzie;
- konfiguracja kontaktów z rolą priorytetu i globalnych słów alarmowych;
- klasyfikacja na serwerze, kolejkowanie w RabbitMQ i powiadomienia push przez FCM;
- różne dźwięki i wzorce wibracji zależnie od priorytetu;
- przypomnienia o nieobsłużonych zdarzeniach CRITICAL i HIGH z potwierdzaniem reakcji;
- testy poprawności klasyfikacji, niezawodności kolejek i wydajności środowiska Docker Compose.

**Poza zakresem [ustalone]:**
- alerty RCB (Cell Broadcast). „Wiadomość zagrożeniowa” to zwykły SMS ze słowem alarmowym. Alerty RCB można co najwyżej wspomnieć w pracy jako możliwe rozszerzenie;
- przypomnienia typu „nie rozmawialiście od 3 dni”. „Czas od ostatniej interakcji” znaczy „babcia dzwoniła 5 godzin temu, a ty nie oddzwoniłeś”;
- iOS, bo system nie udostępnia SMS-ów ani połączeń aplikacjom;
- publikacja w Google Play, bo zasady sklepu nie dopuszczają uprawnień SMS i rejestru połączeń w takiej aplikacji. Instalacja jest z pliku APK.

## 5. Architektura i przepływ zdarzenia

```
 Telefon (Android, React Native + moduł natywny Kotlin)
   │ 1. SMS / połączenie przechwycone przez odbiornik systemowy
   │ 2. zdarzenie zapisane lokalnie (bufor), wysłane REST-em z JWT
   ▼
 Backend (Spring Boot 3, Java)
   │ 3. potok przetwarzania (Chain of Responsibility):
   │    sanityzacja → wyszukanie kontaktu → słowa kluczowe → punktacja → zapis
   │ 4. zapis wiadomości i zdarzenia Outbox w jednej transakcji (PostgreSQL)
   │ 5. publisher Outbox → RabbitMQ (kolejka zależna od priorytetu)
   │ 6. konsument → FCM (push)
   │ 7. monitor przypomnień: ponawia push dla niepotwierdzonych CRITICAL/HIGH
   ▼
 Telefon
   8. powiadomienie z kanałem zależnym od priorytetu (dźwięk, wibracja, omijanie DND)
   9. użytkownik potwierdza reakcję → backend zamyka przypomnienie
```

**Dlaczego przez serwer, skoro SMS i tak jest na telefonie?** Temat pracy wymaga architektury klient-serwer, kolejek i FCM. Merytorycznie serwer daje:
- trwałą historię i stan przypomnień, który przetrwa reinstalację aplikacji i zamknięcie jej przez system;
- jedno miejsce na logikę klasyfikacji, testowalne niezależnie od telefonu;
- niezawodne dostarczanie przez Outbox i kolejki;
- przypomnienia wyzwalane z zewnątrz, odporne na agresywne zamykanie aplikacji przez MIUI i podobne nakładki.

Kosztem jest zależność od internetu (opisana w sekcji 9).

## 6. Model zdarzenia [propozycja]

Telefon wysyła zdarzenie o następującej strukturze:

| Pole | Opis |
|---|---|
| `eventId` | UUID nadany na telefonie; klucz idempotencji, żeby ponowna wysyłka nie zdublowała zdarzenia |
| `type` | `SMS`, `MISSED_CALL`, `ANSWERED_CALL` albo `OUTGOING_CALL` |
| `sender` | numer telefonu; serwer normalizuje go do formatu E.164 (`+48123456789`) |
| `content` | treść SMS-a; dla połączeń brak |
| `occurredAt` | czas zdarzenia na telefonie, a nie czas dotarcia na serwer |

Odbiorcą jest zawsze zalogowany użytkownik, czyli właściciel tokena. Serwer nie przyjmuje odbiorcy w treści żądania.

Rola poszczególnych typów:
- `SMS` i `MISSED_CALL` są klasyfikowane i mogą uruchomić przypomnienie.
- `ANSWERED_CALL` i `OUTGOING_CALL` nie dostają priorytetu. Służą do automatycznego zamykania otwartych przypomnień dla tej osoby (sekcja 8).

Ostateczny kształt zależy od wyniku testu prototypu na telefonie: co da się wiarygodnie odczytać i czy da się wykryć połączenie wychodzące.

## 7. Priorytetyzacja

### 7.1. Zasada [ustalone]

Punkty za rolę kontaktu plus punkty za słowo kluczowe, a suma przechodzi przez progi:

| Poziom | Punkty |
|---|---|
| CRITICAL | 80 i więcej |
| HIGH | 50–79 |
| MEDIUM | 25–49 |
| LOW | poniżej 25 |

### 7.2. Kalibracja

Role kontaktów: NONE, LOW, MEDIUM, HIGH, CRITICAL [ustalone]. Punkty dobrałem tak, żeby **rola mówiła, jaki poziom dostaje zwykła wiadomość od tej osoby**, a słowo kluczowe go podnosiło [propozycja]:

| Rola kontaktu | Punkty | Zwykła wiadomość dostaje | Przykład |
|---|---|---|---|
| CRITICAL | 80 | CRITICAL | babcia |
| HIGH | 50 | HIGH | |
| MEDIUM | 25 | MEDIUM | rodzice |
| LOW | 10 | LOW | słabo znana osoba |
| NONE | 0 | LOW | zapisany kontakt bez priorytetu [ustalone tymczasowo, patrz niżej] |
| (nieznany numer) | 0 | LOW | numer spoza kontaktów |

| Poziom słowa kluczowego (wybierany w UI) | Waga |
|---|---|
| Najwyższy | 55 |
| Wysoki | 40 |
| Średni | 25 |

Sprawdzenie scenariuszy dla słowa „POMOCY” o poziomie najwyższym (55):

| Nadawca | Wynik |
|---|---|
| rodzice (MEDIUM) | 25 + 55 = 80 → CRITICAL (S5) |
| słabo znany (LOW) | 10 + 55 = 65 → HIGH (S6) |
| kontakt NONE | 0 + 55 = 55 → HIGH |
| nieznany numer, opcja wyłączona | 0 → LOW (S7) |
| nieznany numer, opcja włączona | 0 + 55 = 55 → HIGH (S8) |

**NONE a nieznany numer [ustalone tymczasowo]:** oba dają 0 punktów. Różnica jest taka, że dla kontaktu NONE słowa kluczowe działają zawsze, a dla nieznanego numeru tylko po włączeniu opcji. NONE to więc „znam tę osobę, ale jej zwykłe wiadomości mnie nie interesują”.

> **Uwaga – rozwiązanie tymczasowe (2026-11-30).** To znaczenie roli NONE przyjęliśmy na razie, żeby móc ruszyć z implementacją. Nie jest ostateczne i może się zmienić, np. na „wycisz tę osobę całkowicie” (słowa kluczowe też nie działają) albo NONE może zniknąć. W kodzie NONE ma być zwykłą wartością enuma z punktami w konfiguracji, żeby zmiana nie wymagała przebudowy logiki.

Zasady szczegółowe:
- **Liczy się tylko najsilniejsze dopasowane słowo, nie suma** [propozycja]. Bez tego „pilne pilne pomocy” od obcej osoby przebije babcię.
- **Słowa kluczowe są globalne** dla użytkownika, a nie przypisane do kontaktu [ustalone].
- **Nieznane numery:** słowa kluczowe domyślnie nie działają; użytkownik może to włączyć w ustawieniach [ustalone].
- **Połączenia nie mają treści**, więc ich priorytet wynika tylko z roli kontaktu.
- Enum `PriorityRole` w kodzie to NONE, LOW, MEDIUM, HIGH, CRITICAL (zrobione 2026-12-05, migracja V2). Punkty za role są w konfiguracji (`callback.priority.role-points`).

### 7.3. Dopasowanie słów kluczowych [propozycja]

- Bez rozróżniania wielkości liter, z polskimi regułami (`Locale("pl")`): „POMOCY” = „pomocy”.
- Dopasowanie do całych słów, a nie fragmentów: „pilne” nie pasuje do „niepilne”.
- Odmiana: „pomoc”, „pomocy”, „pomóż” to różne formy. Najprostsze rozwiązanie to kilka form przy jednym słowie kluczowym, które użytkownik wpisuje sam, albo dopasowanie po początku słowa („pomo*”).
- Ignorowanie interpunkcji i emoji wokół słowa („POMOCY!!!”).
- **Polskie znaki są ignorowane [ustalone]:** „pomoz” pasuje do słowa „pomóż”, a „POMÓŻ” do „pomoz”. Przed porównaniem treść SMS-a i słowo kluczowe są sprowadzane do tej samej postaci: małe litery, ą→a, ć→c, ę→e, ł→l, ń→n, ó→o, ś→s, ź/ż→z. Powód: tekst w stresie i na starszych telefonach często jest pisany bez ogonków, a fałszywy alarm jest tańszy niż przeoczone „pomoz”. Uwaga: „ł” trzeba zamienić osobno, bo zwykła normalizacja Unicode (NFD) go nie rozkłada.

## 8. Powiadomienia i przypomnienia

### 8.1. Zachowanie według priorytetu [propozycja – interwały do ustalenia]

Interwały 5 i 30 minut to wartości robocze. Będą parametrem konfiguracji, żeby można je było zmienić bez zmiany kodu.

| Poziom | Powiadomienie | Omija wyciszenie | Przypomnienia |
|---|---|---|---|
| CRITICAL | głośny dźwięk alarmowy, długa wibracja | tak | co 5 minut aż do potwierdzenia |
| HIGH | wyraźny dźwięk, krótsza wibracja | nie | co 30 minut aż do potwierdzenia |
| MEDIUM | standardowe powiadomienie | nie | brak |
| LOW | ciche, tylko w historii | nie | brak |

Na Androidzie każdy poziom to osobny kanał powiadomień. Dźwięk i wibrację można też zmienić w ustawieniach aplikacji (tabela `notification_rules`). Omijanie trybu „Nie przeszkadzać” wymaga zgody użytkownika na dostęp do zasad powiadomień.

### 8.2. Treść przypomnienia [propozycja]

Treść zawiera czas od zdarzenia, np. „Babcia dzwoniła 35 minut temu – oddzwoń” albo „Mama napisała »POMOCY« 2 godz. temu – czy zareagowałeś?”. W pushu nie wysyłamy treści SMS-a (sekcja 10). Treść widać po otwarciu aplikacji.

### 8.3. Zamykanie przypomnienia

- **SMS:** użytkownik odpowiada w powiadomieniu albo w aplikacji, czy zareagował [ustalone].
  - „Tak” zamyka przypomnienie.
  - „Nie” jest tylko zapisywane w historii. Przypomnienia idą dalej w tym samym rytmie, jakby nic się nie stało [ustalone].
- **Nieodebrane połączenie:** przycisk „Oddzwoniłem” [ustalone].
- **Automatycznie:** przypomnienie zamyka się, gdy telefon wykryje połączenie wychodzące do tej osoby, także nieodebrane przez nią [ustalone], albo odebrane połączenie od niej. Wymaga to sprawdzenia w prototypie (odczyt rejestru połączeń).

### 8.4. Grupowanie [propozycja]

Dla jednej osoby jest najwyżej jedno otwarte przypomnienie. Jeśli babcia wyśle 5 SMS-ów i raz zadzwoni, użytkownik dostaje jedno przypomnienie („Babcia: 5 wiadomości i 1 nieodebrane połączenie”), a nie 6 równoległych serii. Poziom przypomnienia jest najwyższym poziomem spośród zgrupowanych zdarzeń.

### 8.5. Limit [do ustalenia]

Wartość robocza: CRITICAL bez limitu, HIGH najwyżej przez 12 godzin, potem zdarzenie zostaje tylko w historii jako nieobsłużone. Podobnie jak interwały, limit będzie parametrem konfiguracji.

### 8.6. Lokalny alarm bez internetu [ustalone]

Problem: SMS-y docierają bez internetu, ale alarm nadaje serwer. Bez sieci SMS od babci wyglądałby jak każdy inny.

Rozwiązanie (wersja uproszczona):
- telefon trzyma lokalną kopię numerów kontaktów z rolą CRITICAL, synchronizowaną przy każdej zmianie kontaktów i przy starcie aplikacji;
- gdy przyjdzie od nich SMS albo nieodebrane połączenie, a serwer nie potwierdzi przyjęcia zdarzenia w ciągu kilku sekund (wartość robocza: 10 s), telefon sam pokazuje powiadomienie na kanale CRITICAL;
- dopóki nie ma sieci, telefon sam ponawia przypomnienia w rytmie CRITICAL;
- po odzyskaniu sieci telefon wysyła zdarzenie z tym samym `eventId`, serwer przejmuje przypomnienia, a lokalne się wyłączają. Duplikatu nie ma, bo serwer i telefon rozpoznają to samo `eventId`.

Świadome uproszczenie: lokalnie działa tylko rola CRITICAL, bez słów kluczowych. „POMOCY” od rodziców bez internetu nie podniesie alarmu, dopóki sieć nie wróci. To ograniczenie opisujemy w pracy.

## 9. Przypadki skrajne – oczekiwana reakcja systemu

| Sytuacja | Reakcja |
|---|---|
| Telefon bez internetu | Zdarzenie zostaje w lokalnym buforze i jest wysyłane po odzyskaniu sieci, z kolejnością i czasem `occurredAt`. Dla kontaktów z rolą CRITICAL telefon sam pokazuje alarm (sekcja 8.6) [ustalone]. |
| Serwer niedostępny | Telefon ponawia wysyłkę z rosnącym odstępem. Dzięki `eventId` ponowienie nie tworzy duplikatu. |
| RabbitMQ niedostępny | Zdarzenie czeka w tabeli Outbox i zostanie opublikowane po powrocie brokera. Nic nie ginie. |
| FCM zwraca błąd | Konsument ponawia wysyłkę z rosnącym odstępem (3 razy), potem wiadomość trafia do kolejki DLQ. Monitor przypomnień i tak ponowi push w kolejnym cyklu. |
| Brak tokena FCM (aplikacja niezarejestrowana) | Zdarzenie jest zapisane i widoczne w historii, a push jest pomijany z wpisem w logu. |
| Ten sam numer w różnych formatach (`+48 123…`, `123-456-…`) | Normalizacja do formatu E.164 przy zapisie kontaktu i przy wyszukiwaniu. |
| Dwa kontakty z tym samym numerem | Odrzucenie przy zapisie (409) dzięki ograniczeniu UNIQUE w bazie. |
| Numer zastrzeżony albo brak numeru | Traktowany jak nieznany numer: 0 punktów za rolę, słowa kluczowe według ustawienia. |
| SMS wieloczęściowy | Części są sklejane na telefonie w jedną wiadomość. |
| Ten sam SMS zgłoszony dwa razy (podwójny broadcast, ponowienie) | Deduplikacja po `eventId` na serwerze. |
| Spam ze słowem alarmowym z nieznanego numeru | Słowa kluczowe nie działają dla nieznanych numerów, chyba że użytkownik to włączy. |
| Wiele słów alarmowych w jednej wiadomości | Liczy się najsilniejsze, wagi się nie sumują. |
| Pusta treść SMS-a (np. sam obrazek MMS) | Priorytet tylko z roli kontaktu. MMS na razie poza zakresem. |
| Bardzo długi SMS | Przyjmowany do rozsądnego limitu, np. 2000 znaków; dłuższy jest obcinany. |
| Użytkownik zmienia rolę kontaktu | Dotyczy tylko nowych zdarzeń. Otwarte przypomnienia zostają, jak były. |
| Kontakt usunięty przy otwartym przypomnieniu | Przypomnienie zostaje, z numerem zamiast imienia. |
| Babcia dzwoni ponownie i użytkownik odbiera | Otwarte przypomnienie dla babci zamyka się automatycznie. |
| Telefon w trybie „Nie przeszkadzać” | CRITICAL przebija wyciszenie, jeśli użytkownik udzielił zgody. Pozostałe poziomy respektują wyciszenie. |
| MIUI lub inna nakładka zamyka aplikację w tle | **Sprawdzone 2026-11-30 (Redmi Note 7):** połączenia działają, bo system telefonii sam uruchamia usługę Call Screening. SMS przy wyłączonym Autostarcie **przepada bezpowrotnie** (MIUI nie uruchamia odbiornika). Aplikacja musi więc przy starcie sprawdzać Autostart i ograniczenia baterii i prowadzić użytkownika do ustawień. Wariant z włączonym Autostartem do sprawdzenia. |
| Operator wysyła SMS „Numer X dzwonil do Ciebie… nie nagral wiadomosci” z numerem X jako nadawcą | Zaobserwowane w teście. Taki SMS w ciągu ~2 min od nieodebranego połączenia z tego samego numeru jest dołączany do tego połączenia, a nie tworzy nowego zdarzenia [propozycja]. Bez tego jedno połączenie od babci dałoby 3 zdarzenia CRITICAL. Zrobione 2026-12-12 (P1-14): SMS rozpoznawany po zwrocie operatora i numerze nadawcy w treści; bez zapisanego połączenia sam liczy się jako nieodebrane połączenie. |
| Połączenie odrzucone przez użytkownika (a nie nieodebrane) | [pytanie, 13.2] Propozycja: traktować jak nieodebrane, czyli z przypomnieniami. Odrzucenie zwykle znaczy „nie mogę teraz”, a nie „nie oddzwonię”. |
| Token dostępu wygasł, gdy telefon wysyła zdarzenie w tle | Telefon odświeża token przez refresh token i ponawia wysyłkę. Zdarzenie nie ginie, bo czeka w buforze. |
| Użytkownik usunął konto | Token przestaje działać od razu: filtr sprawdza, czy użytkownik istnieje. |
| Kilka urządzeń jednego użytkownika | Poza zakresem: jedno konto to jeden telefon [propozycja]. |

## 10. Bezpieczeństwo i prywatność

- **Uwierzytelnianie:** JWT z krótkim czasem życia plus refresh token z rotacją. Sekret wyłącznie ze zmiennej środowiskowej; bez niej aplikacja nie startuje.
- **Izolacja danych:** każdy zasób jest sprawdzany pod kątem właściciela (ochrona przed IDOR), a odbiorca zdarzenia zawsze pochodzi z tokena.
- **Rejestracja (P1-17):** najpierw numer telefonu potwierdzony kodem SMS, dopiero potem e-mail i hasło. Kod: 6 cyfr, 10 min, 5 prób. Hasło: co najmniej 8 znaków, mała i wielka litera, cyfra, znak specjalny, wpisywane dwa razy.
- **Ochrona logowania:** limit prób (Bucket4j) na logowaniu, rejestracji i przyjmowaniu zdarzeń, porównanie hasła w stałym czasie także dla nieistniejącego konta, e-maile normalizowane do małych liter.
- **Prywatność treści (RODO):**
  - treść SMS-ów zapisana raz;
  - nie trafia do logów;
  - push FCM niesie tylko identyfikator zdarzenia i poziom, a treść aplikacja pobiera z serwera po uwierzytelnieniu.
- **Dane dostępowe** w zmiennych środowiskowych lub pliku `.env` spoza repozytorium. Porty bazy i brokera dostępne tylko lokalnie.
- **Brak sklejania SQL**, tylko zapytania parametryzowane (JPA).

## 11. Technologie i uzasadnienie

| Warstwa | Technologia | Po co |
|---|---|---|
| Backend | Java 21, Spring Boot 3 | wymaganie tematu; wielowątkowość (scheduler, konsumenci kolejek) |
| Baza | PostgreSQL 15 + Flyway | wymaganie tematu; migracje wersjonowane, Hibernate tylko waliduje schemat |
| Kolejki | RabbitMQ | wymaganie tematu; osobne kolejki dla priorytetów, DLQ, potwierdzenia publikacji |
| Niezawodność | Transactional Outbox | zdarzenie nie zginie między zapisem w bazie a publikacją |
| Push | Firebase Cloud Messaging | wymaganie tematu; dostarcza powiadomienia nawet przy zamkniętej aplikacji |
| Mobile | React Native (Expo SDK 57, development build) | wymaganie tematu; interfejs i konfiguracja |
| Mobile natywnie | moduł Expo w Kotlinie | odbiór SMS-ów i połączeń, niedostępny z poziomu JS |
| Środowisko | Docker Compose | wymaganie tematu; uruchomienie całości i testy wydajności |
| Testy | JUnit 5, Mockito, Testcontainers | testy klasyfikacji (jednostkowe) oraz kolejek i bazy (integracyjne, na prawdziwych kontenerach) |

**Architektura backendu:** warstwowa (web → aplikacja → infrastruktura) z wzorcami Chain of Responsibility (potok), Strategy (punktacja), Transactional Outbox i Repository. W pracy nazywamy ją uczciwie warstwową, a nie heksagonalną.

## 12. Weryfikacja (rozdział testów w pracy)

1. **Poprawność klasyfikacji:** testy jednostkowe dla scenariuszy S1–S8 i przypadków skrajnych z sekcji 9 (słowa, numery, nieznani nadawcy).
2. **Niezawodność kolejek:**
   - test integracyjny „zdarzenie od kontrolera do brokera”;
   - wyłączenie RabbitMQ w trakcie działania: po powrocie brokera nic nie ginie;
   - błąd FCM: wiadomość trafia do DLQ po 3 próbach.
3. **Wydajność:** obciążenie endpointu przyjmowania zdarzeń w Docker Compose. Mierzymy przepustowość i czas od przyjęcia zdarzenia do wysłania pusha.
4. **Na urządzeniu:** tabela z prototypu (SMS, połączenia, aplikacja na wierzchu, w tle i zamknięta) na prawdziwym telefonie z kartą SIM.

## 13. Otwarte pytania

### 13.1. Rola NONE – do powrotu (sekcja 7.2)

Na razie NONE = 0 punktów, słowa kluczowe działają zawsze („znam, ale zwykłe wiadomości mnie nie interesują”). To rozwiązanie tymczasowe. Do rozstrzygnięcia później: zostawić tak, zmienić na „wycisz całkowicie” czy usunąć rolę.

### 13.2. Połączenie odrzucone (sekcja 9)

Czy odrzucone połączenie od kontaktu CRITICAL/HIGH ma dawać przypomnienia tak jak nieodebrane? Rekomendacja: tak. Rejestr połączeń Androida zwykle rozróżnia te dwa typy, więc gdyby odpowiedź brzmiała „nie”, da się to zrobić.

### Rozstrzygnięte 2026-11-30

- Nazwy ról: NONE, LOW, MEDIUM, HIGH, CRITICAL (sekcja 7.2).
- „Nie” przy SMS-ie: zapis w historii, przypomnienia idą dalej bez zmian (8.3).
- Wychodzące połączenie, nawet nieodebrane, zamyka przypomnienie (8.3).
- Interwały i limity przypomnień: do ustalenia, na razie wartości robocze jako parametry konfiguracji (8.1, 8.5).
- Lokalny alarm bez internetu dla kontaktów CRITICAL: robimy, w wersji uproszczonej (8.6).
- Polskie znaki w słowach kluczowych są ignorowane: „pomoz” = „pomóż” (7.3).
- Rola NONE: tymczasowo 0 punktów, słowa kluczowe działają zawsze; wrócimy do tego (7.2, 13.1).
