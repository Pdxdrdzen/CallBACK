# Spike: źródła zdarzeń na Androidzie

Cel: sprawdzić na prawdziwym telefonie, co zwykła aplikacja (nie domyślna aplikacja SMS ani dialer) może odebrać: SMS-y, połączenia i alerty RCB. Wynik określi kształt `IncomingMessageCommand` w backendzie i trafi do rozdziału z analizą ograniczeń platformy.

**Stan po P0-2 (2026-12-12):** prototyp uproszczony według wyników testu – zostały źródła A, B (z odczytem rejestru połączeń) i C. Odczyt powiadomień (D) i próba alertów RCB zostały usunięte z kodu; ich wiersze w tabelach poniżej opisują test z 2026-11-30.

Moduł `callback-sensors` zapisuje każde zdarzenie do pliku w pamięci aplikacji i do logcat (tag `CallbackSensors`). Ekran testowy w `App.js` pokazuje stan uprawnień i listę zdarzeń. Nic nie jest wysyłane do backendu.

## Badane źródła

| Źródło | Mechanizm | Wymaga | Co daje |
| --- | --- | --- | --- |
| A | broadcast `SMS_RECEIVED` (`SmsReceiver`) | uprawnienie `RECEIVE_SMS` | numer nadawcy i pełna treść SMS-a |
| B | broadcast `PHONE_STATE` (`PhoneStateReceiver`) + po IDLE odczyt rejestru połączeń (`CallLogReader`, od P0-2) | `READ_PHONE_STATE`, `READ_CALL_LOG` | stan połączenia (bez numeru na MIUI); z rejestru: numer, typ (MISSED / REJECTED / INCOMING / OUTGOING), czas trwania |
| C | `CallScreeningService` | rola „aplikacja do filtrowania połączeń” (Android 10+) | numer dzwoniącego, bez uprawnień do rejestru połączeń |
| ~~D~~ | ~~`NotificationListenerService`~~ – usunięte w P0-2 | ręczne włączenie „Dostępu do powiadomień” | tytuł i treść powiadomień SMS, połączeń i alertów RCB |
| ~~–~~ | ~~broadcast `SMS_EMERGENCY_CB_RECEIVED` (`CellBroadcastProbeReceiver`)~~ – usunięte w P0-2 | uprawnienie systemowe | próba negatywna (RCB poza zakresem) |

## Przygotowanie komputera (jednorazowo)

1. Zainstaluj Android Studio. Kreator doinstaluje Android SDK i Platform Tools (`adb`).
2. Ustaw zmienne środowiskowe. Gradle może nie działać z domyślnym JDK 25, więc wskaż JDK 21:
   ```powershell
   setx ANDROID_HOME "$env:LOCALAPPDATA\Android\Sdk"
   setx JAVA_HOME "C:\Program Files\Eclipse Adoptium\jdk-21.0.4.7-hotspot"
   ```
   Następnie otwórz nowy terminal.
3. W telefonie włącz opcje programisty i debugowanie USB. Podłącz telefon i sprawdź, czy go widać: `adb devices`.

## Budowa i instalacja

```powershell
cd mobile
npx expo run:android
```

Polecenie wygeneruje folder `android/` (jest w `.gitignore`), zbuduje aplikację, zainstaluje ją na telefonie i uruchomi Metro. Expo Go tu nie zadziała, bo moduł ma własny kod natywny.

## Scenariusze testowe

Na ekranie aplikacji kliknij kolejno **Uprawnienia A/B**, **Rola C** i **Dostęp D**, a potem sprawdź, czy wszystkie kropki są zielone. Każdy scenariusz powtórz w trzech stanach aplikacji: na wierzchu, w tle oraz zamknięta (usunięta z listy ostatnich aplikacji).

1. **SMS:** wyślij SMS z innego telefonu, raz krótki, raz dłuższy niż 160 znaków (wiadomość wieloczęściowa). Oczekiwane: wpis `SMS` z A i `SMS_NOTIFICATION` z D.
2. **Połączenie odebrane:** oczekiwane wpisy `CALL` z B i C, `CALL_NOTIFICATION` z D, potem `CALL_STATE` OFFHOOK i IDLE.
3. **Połączenie nieodebrane:** RINGING, a potem IDLE bez OFFHOOK. Sprawdź, czy D zgłasza powiadomienie o nieodebranym połączeniu.
4. **Numer zastrzeżony:** sprawdź, co zwracają B i C.
5. **Alert RCB:**
   - znajdź pakiet aplikacji alertów: `adb shell pm list packages | findstr /i cellbroadcast`;
   - sprawdź w ustawieniach (zwykle „Bezpieczeństwo i alarmy” lub „Alerty o zagrożeniu”), czy telefon ma opcję alertu testowego albo historię alertów;
   - jeśli przyjdzie prawdziwy alert, sprawdź, czy D zapisał wpis `EMERGENCY_ALERT` i z jaką treścią;
   - jeśli nie da się wywołać alertu, zapisz nazwę pakietu i wersję Androida, a w pracy opisz to jako ograniczenie testu.
6. **Próba negatywna:** po alercie sprawdź, że nie ma wpisu ze źródła `CELL_BROADCAST_BROADCAST`.

Podgląd na żywo w terminalu:
```powershell
adb logcat -s CallbackSensors
```

## Wyniki – test 2026-11-30

Telefon: Xiaomi Redmi Note 7 (MIUI) · Android 10 / API 29 · Domyślna aplikacja SMS: `com.android.mms` · karta SIM aktywna, build debug z Metro.

Scenariusz RCB nie był testowany: alerty RCB są poza zakresem (READAI §4).

| Scenariusz | A | B | C | D | Uwagi |
| --- | --- | --- | --- | --- | --- |
| SMS, aplikacja na wierzchu | ✅ numer E.164, pełna treść | – | – | ✅ ok. 0,2 s po A | D przy kilku SMS-ach podaje „2 wiadomości \| …” (grupowanie MIUI) |
| SMS, aplikacja w tle | ✅ | – | – | ✅ | jak wyżej |
| SMS, aplikacja zamknięta (Autostart wyłączony) | ❌ | – | – | ❌ | **SMS przepadł.** Logcat: `Unable to launch app … for broadcast SMS_RECEIVED: process is not permitted to auto start` |
| Połączenie odebrane | – | ✅ RINGING → OFFHOOK → IDLE, **bez numeru** | ✅ numer w formacie krajowym (bez +48) | ✅ powiadomienie o trwającej rozmowie | |
| Połączenie odrzucone | – | ✅ RINGING → IDLE, bez numeru | ✅ numer | ✅ powiadomienie MIUI „nieodebrane” (sklasyfikowane jako OTHER) | dzwonienie ok. 2 s |
| Połączenie nieodebrane (czas minął), aplikacja w tle | – | ✅ RINGING → IDLE, bez numeru | ✅ numer | ✅ jak wyżej | dzwonienie ok. 30 s; **operator wysłał 2 SMS-y z numerem dzwoniącego jako nadawcą**: „Numer … dzwonil do Ciebie … ale nie nagral wiadomosci” |
| Połączenie nieodebrane, aplikacja zamknięta | – | ✅ | ✅ **system sam uruchomił aplikację** przez usługę Call Screening | ❌ | C działa bez Autostartu, bo system telefonii sam wiąże tę usługę |
| SMS wieloczęściowy | | | | | test 2026-12-12 – niżej |
| Numer zastrzeżony | | | | | nie testowano (nie udało się ukryć numeru po stronie dzwoniącego) |
| SMS z aplikacją zamkniętą i **włączonym** Autostartem | | | | | test 2026-12-12 – niżej |
| Połączenie wychodzące | | | | | test 2026-12-12 – niżej |

### Wnioski

1. **SMS-y: źródło A.** Daje numer E.164 i pełną treść jako pierwsze. D zmienia treść przy grupowaniu powiadomień, więc nie nadaje się do słów kluczowych.
2. **Połączenia: B + C razem.** B rozróżnia odebrane (jest OFFHOOK) od nieodebranych (brak OFFHOOK), ale na tym telefonie nie podaje numeru mimo `READ_CALL_LOG`. C podaje numer, ale nie wie, jak połączenie się skończyło. Odrzuconego i nieodebranego połączenia B nie rozróżnia.
3. **Plan na P0-2:** po przejściu do IDLE odczytać ostatni wpis z rejestru połączeń (`CallLog`). Daje numer, typ (MISSED / REJECTED / INCOMING / OUTGOING) i czas trwania, a przy okazji wykrywa połączenia wychodzące. `adb shell` nie ma dostępu do rejestru na MIUI, więc trzeba to sprawdzić z poziomu aplikacji.
4. **C zostaje.** To jedyne źródło, które zadziałało przy zabitym procesie bez Autostartu.
5. **D do usunięcia.** Nie daje niczego, czego nie dają A, B i C, a po zabiciu procesu przestaje działać.
6. **Autostart MIUI jest krytyczny dla SMS-ów.** Zdarzenie zablokowane przez system nie wraca. Aplikacja musi sprawdzać to ustawienie i ostrzegać użytkownika.
7. **Numery trzeba normalizować do E.164 na telefonie.** A podaje `+48…`, C podaje numer bez prefiksu.
8. **SMS-y operatora z numerem dzwoniącego** trzeba dołączać do nieodebranego połączenia, inaczej jedno połączenie od babci da trzy zdarzenia CRITICAL.

## Wyniki – test 2026-12-12 (po P0-2)

Ten sam telefon (Redmi Note 7, MIUI, Android 10), build debug z Metro. Źródła: A, B + rejestr połączeń, C. Uprawnienia `RECEIVE_SMS`, `READ_PHONE_STATE`, `READ_CALL_LOG` przyznane, rola Call Screening przyznana. Numery w tabeli opisane tylko formatem.

| Scenariusz | A | B (stan) | Rejestr połączeń (po IDLE) | C | Uwagi |
| --- | --- | --- | --- | --- | --- |
| Połączenie nieodebrane | – | RINGING → IDLE, bez numeru | ✅ `MISSED`, numer `+48…`, **29 s** | ✅ numer `+48…` | wpis z rejestru 1,5 s po IDLE (pierwsza próba odczytu); MIUI zapisuje przy nieodebranym czas dzwonienia, nie 0 |
| Połączenie odrzucone | – | RINGING → IDLE (4 s), bez numeru | ✅ `REJECTED`, `+48…`, 0 s | ✅ numer | rejestr rozróżnia odrzucone i nieodebrane – sam stan B wygląda tak samo |
| Połączenie odebrane | – | RINGING → OFFHOOK → IDLE | ✅ `INCOMING`, `+48…`, 10 s | ✅ numer | czas = sama rozmowa (zgodny z OFFHOOK → IDLE) |
| Połączenie wychodzące (rozmówca odrzucił) | – | OFFHOOK bez RINGING → IDLE | ✅ `OUTGOING`, `+48…`, 0 s | – (C widzi tylko przychodzące) | **pierwsze źródło połączeń wychodzących**; numer tak, jak go wybrano |
| SMS wieloczęściowy (217 znaków, polskie litery) | ✅ 4 części sklejone w jedną treść, polskie znaki poprawne | – | – | – | polskie litery → kodowanie UCS-2, ok. 67 znaków na część |
| SMS, aplikacja zamknięta (karta usunięta z ostatnich), **Autostart włączony** | ✅ SMS zapisany, ekran aplikacji nie otwarty | – | – | – | patrz niżej: proces podniósł system przez usługę C |
| Numer zastrzeżony | | | | | nie testowano; kod: rejestr z `presentation ≠ ALLOWED` → `sender = null`, ekran pokazuje „numer zastrzeżony” |

**Zamknięcie aplikacji a Call Screening.** Po usunięciu karty z ostatnich aplikacji MIUI zabił proces (`Killing … SwipeUpClean`), a **po sekundzie system telefonii uruchomił go ponownie**, żeby podpiąć `CallbackScreeningService` (`Start proc … for service … CallbackScreeningService caller=com.android.server.telecom`). SMS wysłany chwilę później trafił do odbiornika A w tym procesie. Rola Call Screening trzyma więc aplikację przy życiu także dla SMS-ów. Przypadek „proces martwy i nie ma kto go podnieść” przy włączonym Autostarcie nie został osobno odtworzony (wymuszone zatrzymanie `force-stop` blokuje wszystkie broadcasty z definicji Androida, więc nie jest miarodajne).

### Wnioski po P0-2

1. **Rejestr połączeń zastępuje numer z B.** Po każdym połączeniu jest jeden wpis z numerem w formacie E.164 (ten operator), typem i czasem trwania. Wystarczy jako jedyne źródło „jak skończyło się połączenie”; C zostaje jako szybki sygnał w chwili dzwonienia i kotwica dla procesu.
2. **Typ połączenia, nie czas trwania**, rozstrzyga, czy połączenie było odebrane: nieodebrane ma na MIUI 29 s.
3. **Połączenia wychodzące są wykrywane** (typ `OUTGOING`) – to zdarzenie `OUTGOING_CALL`, które na serwerze zamyka przypomnienie. Rejestr nie odróżnia „oddzwoniłem i rozmawialiśmy” od „próbowałem, nie odebrał” inaczej niż czasem trwania (0 s).
4. **Format numeru zależy od sieci:** 30.11 C podał numer krajowy, 12.12 `+48…`. Normalizacja do E.164 zostaje obowiązkowa.
5. **Wpis jest zgłaszany raz** (zapamiętane `_ID`), mimo że IDLE potrafi przyjść dwa razy.
6. **SMS przy zamkniętej aplikacji dotarł** – przy włączonym Autostarcie i przyznanej roli Call Screening. Ekran kontroli ustawień (P1-15) powinien pilnować obu.

## Znane ograniczenia do opisania w pracy

- **Google Play:** sklep pozwala na `RECEIVE_SMS` i `READ_CALL_LOG` tylko domyślnym aplikacjom SMS lub telefonu. Źródła A i B działają tylko przy instalacji spoza sklepu. C i D tych uprawnień nie wymagają.
- **Android 15+:** system może ukrywać przed odbiornikiem powiadomień treść wiadomości uznanych za wrażliwe, np. kodów jednorazowych.
- **Producenci telefonów** (Xiaomi, Huawei, Samsung) mogą zabijać aplikację w tle. Warto zanotować, na jakim telefonie robiony był test.
- **iOS** nie udostępnia żadnego z tych mechanizmów, więc część kliencka jest tylko na Androida.
