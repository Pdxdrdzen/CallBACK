import * as SecureStore from 'expo-secure-store';

// Tokeny w SecureStore (Android Keystore), nigdy w AsyncStorage – P1-9.
const ACCESS_KEY = 'callback.accessToken';
const REFRESH_KEY = 'callback.refreshToken';
const EXPIRES_KEY = 'callback.accessExpiresAt';
const SETUP_KEY = 'callback.setupDone';
// Klucz sprzed P1-8 (jeden 24-godzinny token) – usuwany przy wylogowaniu i nowym logowaniu.
const LEGACY_TOKEN_KEY = 'callback.token';

export async function loadSession() {
  const [accessToken, refreshToken, expiresAt, setupDone] = await Promise.all([
    SecureStore.getItemAsync(ACCESS_KEY),
    SecureStore.getItemAsync(REFRESH_KEY),
    SecureStore.getItemAsync(EXPIRES_KEY),
    SecureStore.getItemAsync(SETUP_KEY),
  ]);
  if (!refreshToken) {
    return { tokens: null, setupDone: setupDone === 'true' };
  }
  return {
    tokens: { accessToken, refreshToken, expiresAt: Number(expiresAt) || 0 },
    setupDone: setupDone === 'true',
  };
}

/** Odpowiedź z /auth/login, /register lub /refresh → tokeny z czasem wygaśnięcia access tokenu. */
export function tokensFromResponse(response) {
  return {
    accessToken: response.accessToken,
    refreshToken: response.refreshToken,
    expiresAt: Date.now() + (response.expiresIn ?? 900) * 1000,
  };
}

export async function saveTokens(tokens) {
  await Promise.all([
    SecureStore.setItemAsync(ACCESS_KEY, tokens.accessToken),
    SecureStore.setItemAsync(REFRESH_KEY, tokens.refreshToken),
    SecureStore.setItemAsync(EXPIRES_KEY, String(tokens.expiresAt)),
    SecureStore.deleteItemAsync(LEGACY_TOKEN_KEY),
  ]);
}

export async function markSetupDone() {
  await SecureStore.setItemAsync(SETUP_KEY, 'true');
}

export async function clearSession() {
  await Promise.all(
    [ACCESS_KEY, REFRESH_KEY, EXPIRES_KEY, SETUP_KEY, LEGACY_TOKEN_KEY].map((k) => SecureStore.deleteItemAsync(k)),
  );
}
