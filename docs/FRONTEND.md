# Frontend – aplikacja mobilna (wersja wstępna)

Stan na 2026-12-07. Wersja „żeby coś było”: działa z backendem, pozwala ustawić kontakty i słowa alarmowe, pokazuje panel i podgląd czujników telefonu. Od 2026-12-12 wysyła SMS-y i połączenia na serwer (P1-10, opis w `docs/NOTATKI-IMPLEMENTACYJNE.md` §2.31), a od 2026-12-13 pokazuje otwarte przypomnienia na Panelu i jako powiadomienia z przyciskami (P1-12, §2.32) oraz ekran „Czy CallBACK będzie działać?” na zakładce „Telefon” (P1-15, §2.33) i ustawienia dźwięku/wibracji per poziom (P1-11, §2.34). Bez internetu telefon sam alarmuje o kontaktach krytycznych (P1-13, §2.35).

## Przepływ

```
logowanie / rejestracja
        │ nowe konto
        ▼
krok 1: kontakty i ich role  ──►  krok 2: słowa alarmowe  ──►  panel
        │ istniejące konto ─────────────────────────────────────▲
```

Po konfiguracji aplikacja ma cztery zakładki: **Panel**, **Kontakty**, **Słowa**, **Telefon**.

| Ekran | Plik | Co robi |
|---|---|---|
| Logowanie | `src/screens/AuthScreen.js` | logowanie i rejestracja (z numerem telefonu); błędy walidacji z backendu pod polami |
| Kontakty | `src/screens/ContactsScreen.js` | lista posortowana od roli krytycznej; dodawanie, edycja, usuwanie; wybór roli z opisem skutku |
| Słowa | `src/screens/KeywordsScreen.js` | dodawanie słowa z poziomem (najwyższy / wysoki / średni), podpowiedzi, usuwanie z potwierdzeniem |
| Panel | `src/screens/PanelScreen.js`, `src/screens/RemindersSection.js` | karta „Czeka na twoją reakcję” (otwarte przypomnienia: Oddzwoń / Zareagowałem / Jeszcze nie), numer użytkownika, pasek i liczniki ról, rotujące podpowiedzi „Jak to działa”, osoby z przypomnieniami, słowa, stan uprawnień telefonu |
| Telefon | `src/screens/SensorsScreen.js` | dawny ekran testowy prototypu: nadanie uprawnień i roli wykrywania połączeń, lista odebranych SMS-ów i połączeń |

Pozostałe pliki: `src/api.js` (klient REST, błędy `{message, fields}`), `src/session.js` (token i flaga konfiguracji w `expo-secure-store`), `src/catalog.js` (role i poziomy z opisami), `src/ui.js` (komponenty), `src/theme.js` (kolory i typografia).

## Wygląd

Druga wersja (2026-12-07, branch `callBACK-mobile-styl-fiolet-zloto`). Na życzenie: nowocześniej, tło royal purple, białe litery, akcent sun gold.

- Paleta: tło `#3A1A78`, jaśniejsza powierzchnia `#46248C` (pola, karty), tekst biały i biały z przezroczystością (drugorzędny, wyciszony), akcent złoty `#FFC23D`, tekst na złocie `#2A1259`. Bez gradientów i bez cieni.
- Poziomy bez tęczy: skala jasności zamiast osobnych kolorów. Krytyczny – złote wypełnienie, wysoki – złoty kontur, średni – biały kontur, niski – przygaszony, brak – ledwo widoczny. Odznaki to „pigułki” bez kropki.
- Font: Bricolage Grotesque (Google Fonts, licencja OFL) w grubościach 400–800, wbudowany w APK przez plugin `expo-font` w `app.json` jako rodzina `Bricolage`. Na Androidzie grubość wybiera `fontWeight`. Style tekstu: `type` w `src/theme.js`.
- Zaokrąglenia 8–20 px, przyciski i pola wypełnione, etykiety wersalikami z rozstrzeleniem.
- Bez ikon: zakładki tekstowe z krótką złotą kreską, przejście do sekcji to strzałka „→” w złotym kółku.
- Panel: u góry numer telefonu użytkownika (`GET /api/v1/users/me`); konto bez numeru widzi kartę „Podaj swój numer”. Karta „Jak to działa” co 5,5 s płynnie (zanik + lekkie przesunięcie) zmienia podpowiedź: przykłady z danych użytkownika (np. średnia rola + słowo najwyższe) i ogólne skutki ustawień. Dotknięcie przełącza od razu.
- Logo: „call” bielą + „BACK” na złotym prostokącie. Ikona „cB” w tych barwach, generowana skryptem Pillow z pliku fontu Bricolage; widać ją po `npx expo prebuild` i nowym buildzie.

## Uruchomienie

1. Backend na porcie 8080 (z `JWT_SECRET`, patrz README §1.5). Bez Dockera: `.\gradlew.bat bootTestRun` w `backend/` – baza H2 w pamięci, dane znikają po zatrzymaniu.
2. Telefon przez USB i przekierowanie portów:
   ```powershell
   adb reverse tcp:8080 tcp:8080
   adb reverse tcp:8081 tcp:8081
   ```
3. W `mobile/`: `npx expo start`, a aplikacja na telefonie pobierze kod z Metro. Inny adres backendu: zmienna `EXPO_PUBLIC_API_URL`.
4. Po zmianie zależności natywnych (np. `expo-secure-store`) trzeba przebudować APK (`npx expo run:android` albo `gradlew assembleDebug` w `mobile/android`).
5. Jeśli build pada na „Filename longer than 260 characters”, buduj z krótkiej ścieżki: `subst X: <ścieżka repo>`, usuń `mobile\android\app\.cxx`, uruchom build z `X:\mobile\android` (sam `expo prebuild` zawsze ze ścieżki `C:\…`), na końcu `subst X: /d` (szczegóły: NOTATKI §1.13).

## Znane braki

- Brak odświeżania tokena: po 24 h trzeba zalogować się ponownie (P1-8).
- Lista kontaktów pobiera jedną stronę do 200 pozycji.
- Numer telefonu jest zapisywany tak, jak go wpisano; normalizacja do E.164 to P0-5.
- Rozróżnienie 404 / 409 w błędach backendu – P1-7.
- Brak trybu ciemnego, brak testów komponentów.
