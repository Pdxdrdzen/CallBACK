import * as SecureStore from 'expo-secure-store';

const TOKEN_KEY = 'callback.token';
const SETUP_KEY = 'callback.setupDone';

export async function loadSession() {
  const [token, setupDone] = await Promise.all([
    SecureStore.getItemAsync(TOKEN_KEY),
    SecureStore.getItemAsync(SETUP_KEY),
  ]);
  return { token, setupDone: setupDone === 'true' };
}

export async function saveToken(token) {
  await SecureStore.setItemAsync(TOKEN_KEY, token);
}

export async function markSetupDone() {
  await SecureStore.setItemAsync(SETUP_KEY, 'true');
}

export async function clearSession() {
  await Promise.all([
    SecureStore.deleteItemAsync(TOKEN_KEY),
    SecureStore.deleteItemAsync(SETUP_KEY),
  ]);
}

export function emailFromToken(token) {
  try {
    const payload = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
    return JSON.parse(atob(payload)).sub ?? null;
  } catch {
    return null;
  }
}
