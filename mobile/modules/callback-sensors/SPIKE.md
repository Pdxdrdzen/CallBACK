# Spike: źródła zdarzeń na Androidzie

Cel: sprawdzić na prawdziwym telefonie, co zwykła aplikacja (nie domyślna aplikacja SMS ani dialer) może odebrać: SMS-y, połączenia i alerty RCB. Wynik określi kształt `IncomingMessageCommand` w backendzie i trafi do rozdziału z analizą ograniczeń platformy.

Moduł `callback-sensors` zapisuje każde zdarzenie do pliku w pamięci aplikacji i do logcat (tag `CallbackSensors`). Ekran testowy w `App.js` pokazuje stan uprawnień i listę zdarzeń. Nic nie jest wysyłane do backendu.

## Badane źródła

| Źródło | Mechanizm | Wymaga | Co daje |
| --- | --- | --- | --- |
| A | broadcast `SMS_RECEIVED` (`SmsReceiver`) | uprawnienie `RECEIVE_SMS` | numer nadawcy i pełna treść SMS-a |
| B | broadcast `PHONE_STATE` (`PhoneStateReceiver`) | `READ_PHONE_STATE`, numer tylko z `READ_CALL_LOG` | dzwonienie, odebranie, rozłączenie; z tego wynika połączenie nieodebrane |
| C | `CallScreeningService` | rola „aplikacja do filtrowania połączeń” (Android 10+) | numer dzwoniącego, bez uprawnień do rejestru połączeń |
| D | `NotificationListenerService` | ręczne włączenie „Dostępu do powiadomień” | tytuł i treść powiadomień SMS, połączeń i alertów RCB |
| – | broadcast `SMS_EMERGENCY_CB_RECEIVED` (`CellBroadcastProbeReceiver`) | uprawnienie systemowe | próba negatywna, oczekiwany wynik: brak wpisów |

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
| SMS wieloczęściowy | | | | | nie testowano |
| Numer zastrzeżony | | | | | nie testowano |
| SMS z aplikacją zamkniętą i **włączonym** Autostartem | | | | | nie testowano – do powtórzenia |
| Połączenie wychodzące | | | | | nie testowano |

### Wnioski

1. **SMS-y: źródło A.** Daje numer E.164 i pełną treść jako pierwsze. D zmienia treść przy grupowaniu powiadomień, więc nie nadaje się do słów kluczowych.
2. **Połączenia: B + C razem.** B rozróżnia odebrane (jest OFFHOOK) od nieodebranych (brak OFFHOOK), ale na tym telefonie nie podaje numeru mimo `READ_CALL_LOG`. C podaje numer, ale nie wie, jak połączenie się skończyło. Odrzuconego i nieodebranego połączenia B nie rozróżnia.
3. **Plan na P0-2:** po przejściu do IDLE odczytać ostatni wpis z rejestru połączeń (`CallLog`). Daje numer, typ (MISSED / REJECTED / INCOMING / OUTGOING) i czas trwania, a przy okazji wykrywa połączenia wychodzące. `adb shell` nie ma dostępu do rejestru na MIUI, więc trzeba to sprawdzić z poziomu aplikacji.
4. **C zostaje.** To jedyne źródło, które zadziałało przy zabitym procesie bez Autostartu.
5. **D do usunięcia.** Nie daje niczego, czego nie dają A, B i C, a po zabiciu procesu przestaje działać.
6. **Autostart MIUI jest krytyczny dla SMS-ów.** Zdarzenie zablokowane przez system nie wraca. Aplikacja musi sprawdzać to ustawienie i ostrzegać użytkownika.
7. **Numery trzeba normalizować do E.164 na telefonie.** A podaje `+48…`, C podaje numer bez prefiksu.
8. **SMS-y operatora z numerem dzwoniącego** trzeba dołączać do nieodebranego połączenia, inaczej jedno połączenie od babci da trzy zdarzenia CRITICAL.

## Znane ograniczenia do opisania w pracy

- **Google Play:** sklep pozwala na `RECEIVE_SMS` i `READ_CALL_LOG` tylko domyślnym aplikacjom SMS lub telefonu. Źródła A i B działają tylko przy instalacji spoza sklepu. C i D tych uprawnień nie wymagają.
- **Android 15+:** system może ukrywać przed odbiornikiem powiadomień treść wiadomości uznanych za wrażliwe, np. kodów jednorazowych.
- **Producenci telefonów** (Xiaomi, Huawei, Samsung) mogą zabijać aplikację w tle. Warto zanotować, na jakim telefonie robiony był test.
- **iOS** nie udostępnia żadnego z tych mechanizmów, więc część kliencka jest tylko na Androida.
