# Frontend – aplikacja mobilna (wersja wstępna)

Stan na 2026-12-22. Od tego dnia aplikacja ma nowy, jasny wygląd i prostszy układ (P1-16, §2.39). Od 2026-12-12 wysyła SMS-y i połączenia na serwer (P1-10, opis w `docs/NOTATKI-IMPLEMENTACYJNE.md` §2.31), a od 2026-12-13 pokazuje otwarte przypomnienia na ekranie Start i jako powiadomienia z przyciskami (P1-12, §2.32) oraz ekran „Czy CallBACK będzie działać?” (P1-15, §2.33; dziś Ustawienia → „Konfiguracja urządzenia”) i ustawienia dźwięku/wibracji per poziom (P1-11, §2.34). Bez internetu telefon sam alarmuje o kontaktach krytycznych (P1-13, §2.35).

## Przepływ

```
logowanie / rejestracja (numer ──► kod z SMS-a ──► imię, e-mail i hasło)
        │ nowe konto
        ▼
krok 1: kontakty i ich role  ──►  krok 2: słowa alarmowe  ──►  Start
        │ istniejące konto ─────────────────────────────────────▲
```

Po konfiguracji aplikacja ma cztery zakładki: **Start**, **Kontakty**, **Słowa**, **Ustawienia**. Każdy ekran odświeża się przeciągnięciem w dół.

| Ekran | Plik | Co robi |
|---|---|---|
| Logowanie | `src/screens/AuthScreen.js` | logowanie; błędy z backendu pod polami |
| Rejestracja (P1-17) | `src/screens/RegisterScreen.js`, `src/password.js` | trzy kroki: numer telefonu, kod z SMS-a (z odliczaniem do ponownej wysyłki), imię, e-mail i hasło z listą wymagań odhaczaną na żywo i powtórzeniem hasła |
| Start | `src/screens/HomeScreen.js`, `src/screens/RemindersSection.js` | powitanie po imieniu (bez imienia: „Dzień dobry!” / „Dobry wieczór!”), kto czeka na reakcję (Oddzwoń / Zareagowałem / Przypomnij później, krytyczne na górze) i czy CallBACK działa |
| Kontakty | `src/screens/ContactsScreen.js` | lista od priorytetu krytycznego; pusty ekran z przykładami do dotknięcia i linkiem „jak to działa”; dodawanie, edycja, usuwanie z potwierdzeniem |
| Słowa | `src/screens/KeywordsScreen.js` | lista słów, pusty ekran jak w kontaktach, dodawanie z podpowiedziami i poziomem, usuwanie z potwierdzeniem |
| Ustawienia | `src/screens/SettingsScreen.js` | wejścia do ekranów poniżej, „Twoje dane” (imię i numer), „Jak to działa”, wylogowanie |
| Ustawienia powiadomień | `src/screens/NotificationsScreen.js` | dźwięk, wibracja i „Nie przeszkadzać” dla każdego poziomu |
| Konfiguracja urządzenia | `src/screens/SetupScreen.js` | ustawienia telefonu do poprawienia, z przyciskiem i krótkim „dlaczego” |
| Zdarzenia (dla programisty) | `src/screens/DevEventsScreen.js` | odebrane SMS-y i połączenia, kolejka wysyłki, ostatni błąd; tylko z `EXPO_PUBLIC_DEV_TOOLS=1` w wersji deweloperskiej |

Pozostałe pliki: `src/api.js` (klient REST, błędy `{message, fields}`), `src/session.js` (stan lokalny), `src/catalog.js` (poziomy z opisami, odmiana, format numeru), `src/ui.js` (komponenty), `src/theme.js` (kolory i typografia), `src/useBack.js` (przycisk wstecz), `plugins/withAccentColor.js` (kolor przycisków w oknach systemowych).

## Wygląd

Trzecia wersja (2026-12-22, P1-16). Cel: czytelność i prostota; uzasadnienie ze źródłami w `docs/NOTATKI-IMPLEMENTACYJNE.md` §2.39.

- Kolory: tło `#F7F5FA`, białe karty, tekst `#1C1629`, tekst pomocniczy `#5A5368`, fiolet `#4B2A9B` (główny przycisk, zaznaczenie), złoty `#FFC23D`, czerwony `#B3261E` dla błędów i usuwania, brązowy `#8A5300` dla ustawień do poprawienia, zielony `#1E6B3C` dla „działa”. Bez cieni i gradientów.
- Poziomy: krytyczny (i słowo „najwyższy”) – czerwone wypełnienie `#C62828`, wysoki – złote, średni – jasnofioletowe, niski – obrys, brak – delikatny obrys. Zawsze z nazwą.
- Czcionka: Atkinson Hyperlegible Next (OFL), grubości 400 / 600 / 700, wbudowana w APK jako rodzina `Atkinson`. Tytuł 28, nagłówek 20, tekst 17, pomocniczy 16, najmniejszy 14. Bez wersalików.
- Układ: jeden główny przycisk w widoku lub karcie, miejsca dotyku min. 48 dp, listy w białych kartach.
- Ikony Feather (`@expo/vector-icons`), w zakładkach zawsze z podpisem.
- Teksty: krótkie zdania, jak do znajomego, bez pojęć technicznych. Mówimy o priorytecie kontaktu, nigdy o tym, że ktoś jest „ważny” albo „mniej ważny”.
- Powiększony tekst systemowy działa (sprawdzone 150%); tylko podpisy zakładek i przełączników dźwięku mają ograniczenie, żeby się mieściły.
- Ikona aplikacji bez zmian (fiolet i złoto).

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

- SMS z kodem jest symulowany: kod widać tylko w logu backendu (linia „SMS (symulacja…)”), dopóki nie zostanie podłączony dostawca SMS-ów.
- Zmiana numeru w Ustawienia → „Twoje dane” nie wymaga jeszcze kodu.
- Brak odświeżania tokena: po 24 h trzeba zalogować się ponownie (P1-8).
- Lista kontaktów pobiera jedną stronę do 200 pozycji.
- Numer telefonu jest zapisywany tak, jak go wpisano; normalizacja do E.164 to P0-5.
- Rozróżnienie 404 / 409 w błędach backendu – P1-7.
- Brak trybu ciemnego (opcjonalny), brak testów komponentów.
