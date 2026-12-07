# Frontend – aplikacja mobilna (wersja wstępna)

Stan na 2026-12-07. Wersja „żeby coś było”: działa z backendem, pozwala ustawić kontakty i słowa alarmowe, pokazuje panel i podgląd czujników telefonu. Nie wysyła jeszcze zdarzeń na serwer i nie pokazuje przypomnień (ROADMAP P1-10, P1-12).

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
| Logowanie | `src/screens/AuthScreen.js` | logowanie i rejestracja; błędy walidacji z backendu pod polami |
| Kontakty | `src/screens/ContactsScreen.js` | lista posortowana od roli krytycznej; dodawanie, edycja, usuwanie; wybór roli z opisem skutku |
| Słowa | `src/screens/KeywordsScreen.js` | dodawanie słowa z poziomem (najwyższy / wysoki / średni), podpowiedzi, usuwanie z potwierdzeniem |
| Panel | `src/screens/PanelScreen.js` | pasek i liczniki ról, osoby z przypomnieniami, słowa, przykład działania na danych użytkownika, stan uprawnień telefonu |
| Telefon | `src/screens/SensorsScreen.js` | dawny ekran testowy prototypu: nadanie uprawnień i roli wykrywania połączeń, lista odebranych SMS-ów i połączeń |

Pozostałe pliki: `src/api.js` (klient REST, błędy `{message, fields}`), `src/session.js` (token i flaga konfiguracji w `expo-secure-store`), `src/catalog.js` (role i poziomy z opisami), `src/ui.js` (komponenty), `src/theme.js` (kolory i typografia).

## Wygląd

- Paleta „papier i atrament”: tło kremowe `#EEE8DC`, tekst prawie czarny z zieleni `#1D2420`, przyciski butelkowa zieleń `#23382D`, akcent terakota `#B5502F`. Bez gradientów.
- Kolory poziomów: krytyczny – ciemna czerwień, wysoki – bursztyn, średni – oliwka, niski – łupek, brak – szarość.
- Typografia: szeryfowa kursywa do nagłówków i logo, krój monospace do etykiet, przycisków i numerów telefonów. Systemowe kroje Androida (`serif`, `monospace`), bez dodatkowych paczek.
- Bez ikon: zakładki i akcje są tekstowe, stan zaznaczony kreską.
- Logo: „call” kursywą + „BACK” w terakotowym prostokącie. Ikona aplikacji: skrót „cB” w tym samym stylu (`assets/icon.png` i warianty adaptacyjne). Pliki ikon generuje skrypt Pillow (kroje Georgia Italic i Consolas Bold); ikonę widać na telefonie dopiero po `npx expo prebuild` i nowym buildzie.

## Uruchomienie

1. Backend na porcie 8080 (z `JWT_SECRET`, patrz README §1.5). Bez Dockera: `.\gradlew.bat bootTestRun` w `backend/` – baza H2 w pamięci, dane znikają po zatrzymaniu.
2. Telefon przez USB i przekierowanie portów:
   ```powershell
   adb reverse tcp:8080 tcp:8080
   adb reverse tcp:8081 tcp:8081
   ```
3. W `mobile/`: `npx expo start`, a aplikacja na telefonie pobierze kod z Metro. Inny adres backendu: zmienna `EXPO_PUBLIC_API_URL`.
4. Po zmianie zależności natywnych (np. `expo-secure-store`) trzeba przebudować APK (`npx expo run:android` albo `gradlew assembleDebug` w `mobile/android`).
5. Jeśli build pada na „Filename longer than 260 characters”, buduj z krótkiej ścieżki: `subst X: <ścieżka repo>`, usuń `mobile\android\app\.cxx`, uruchom build z `X:\mobile\android`, na końcu `subst X: /d` (szczegóły: NOTATKI §1.13).

## Znane braki

- Brak odświeżania tokena: po 24 h trzeba zalogować się ponownie (P1-8).
- Lista kontaktów pobiera jedną stronę do 200 pozycji.
- Numer telefonu jest zapisywany tak, jak go wpisano; normalizacja do E.164 to P0-5.
- Rozróżnienie 404 / 409 w błędach backendu – P1-7.
- Brak trybu ciemnego, brak testów komponentów.
