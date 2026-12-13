import * as SecureStore from 'expo-secure-store';
import CallbackSensors from '../modules/callback-sensors';
import { API_URL } from './config';

// Od P1-10 tokeny trzyma moduł natywny (Android Keystore). W SecureStore zostaje tylko informacja,
// czy konfiguracja przy pierwszym uruchomieniu została zakończona.
const SETUP_KEY = 'callback.setupDone';

// Klucze z P1-9 (tokeny w SecureStore) i sprzed P1-8 (jeden token) – przenoszone albo usuwane.
const LEGACY_ACCESS_KEY = 'callback.accessToken';
const LEGACY_REFRESH_KEY = 'callback.refreshToken';
const LEGACY_EXPIRES_KEY = 'callback.accessExpiresAt';
const LEGACY_TOKEN_KEY = 'callback.token';
const LEGACY_KEYS = [LEGACY_ACCESS_KEY, LEGACY_REFRESH_KEY, LEGACY_EXPIRES_KEY, LEGACY_TOKEN_KEY];

/**
 * Jednorazowe przeniesienie sesji z SecureStore (P1-9) do modułu natywnego, żeby aktualizacja
 * aplikacji nie wylogowała użytkownika.
 */
export async function migrateLegacyTokens() {
  const refreshToken = await SecureStore.getItemAsync(LEGACY_REFRESH_KEY);
  if (refreshToken && !CallbackSensors.hasSession()) {
    const accessToken = (await SecureStore.getItemAsync(LEGACY_ACCESS_KEY)) ?? '';
    const expiresAt = Number(await SecureStore.getItemAsync(LEGACY_EXPIRES_KEY)) || 0;
    const expiresIn = Math.max(0, Math.floor((expiresAt - Date.now()) / 1000));
    await CallbackSensors.setSession(API_URL, accessToken, refreshToken, expiresIn);
  }
  await Promise.all(LEGACY_KEYS.map((k) => SecureStore.deleteItemAsync(k)));
}

export async function isSetupDone() {
  return (await SecureStore.getItemAsync(SETUP_KEY)) === 'true';
}

export async function markSetupDone() {
  await SecureStore.setItemAsync(SETUP_KEY, 'true');
}

/** Stan aplikacji poza tokenami – czyszczony przy wylogowaniu i końcu sesji. */
export async function clearLocalState() {
  await SecureStore.deleteItemAsync(SETUP_KEY);
}
