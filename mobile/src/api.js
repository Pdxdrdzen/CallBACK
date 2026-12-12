import { clearSession, saveTokens, tokensFromResponse } from './session';

export const API_URL = process.env.EXPO_PUBLIC_API_URL ?? 'http://localhost:8080';

/** Odśwież access token, gdy zostało mniej niż tyle ms (zapas na opóźnienie sieci i różnicę zegarów). */
const REFRESH_MARGIN_MS = 60_000;

export class ApiError extends Error {
  constructor(message, status, fields = {}) {
    super(message);
    this.status = status;
    this.fields = fields;
  }

  /** Sesja się skończyła – trzeba zalogować się ponownie. */
  get unauthorized() {
    return this.status === 401 || this.status === 403;
  }
}

// --- Sesja (P1-9) -----------------------------------------------------------------------------
// Klient sam trzyma tokeny: ekrany nie przekazują już tokenu do każdego wywołania.

let tokens = null;
let refreshing = null;
let onExpired = () => {};

/** Ustawia tokeny wczytane z SecureStore albo po zalogowaniu (null = wylogowany). */
export function setTokens(value) {
  tokens = value;
}

/** Wywoływane, gdy refresh token przestał działać – aplikacja wraca do ekranu logowania. */
export function onSessionExpired(callback) {
  onExpired = callback;
}

/**
 * Jedno odświeżenie naraz. Refresh token jest jednorazowy (P1-8): dwa równoległe odświeżenia tym
 * samym tokenem serwer uznałby za kradzież i unieważnił sesję. Kolejne wywołania czekają na wynik.
 */
function refreshTokens() {
  if (!refreshing) {
    refreshing = (async () => {
      const current = tokens;
      if (!current?.refreshToken) throw new ApiError('Sesja wygasła, zaloguj się ponownie', 401);
      try {
        const response = await send('/api/v1/auth/refresh', {
          method: 'POST',
          body: { refreshToken: current.refreshToken },
        });
        tokens = tokensFromResponse(response);
        await saveTokens(tokens);
      } catch (e) {
        if (e.unauthorized) {
          tokens = null;
          await clearSession();
          onExpired();
        }
        throw e;
      }
    })().finally(() => {
      refreshing = null;
    });
  }
  return refreshing;
}

async function authorized(path, options = {}) {
  if (refreshing) await refreshing;
  if (tokens && tokens.expiresAt - Date.now() < REFRESH_MARGIN_MS) {
    await refreshTokens();
  }
  try {
    return await send(path, { ...options, accessToken: tokens?.accessToken });
  } catch (e) {
    // Access token mógł wygasnąć mimo zapasu (uśpiony telefon) – jedno odświeżenie i ponowienie.
    if (e.status !== 401 || !tokens) throw e;
    await refreshTokens();
    return send(path, { ...options, accessToken: tokens.accessToken });
  }
}

async function send(path, { method = 'GET', body, accessToken } = {}) {
  let response;
  try {
    response = await fetch(`${API_URL}${path}`, {
      method,
      headers: {
        'Content-Type': 'application/json',
        ...(accessToken ? { Authorization: `Bearer ${accessToken}` } : {}),
      },
      body: body ? JSON.stringify(body) : undefined,
    });
  } catch {
    throw new ApiError('Brak połączenia z serwerem', 0);
  }

  if (response.status === 204) return null;

  const text = await response.text();
  const data = text ? safeJson(text) : null;

  if (!response.ok) {
    const message =
      data?.message ??
      (response.status === 429
        ? 'Za dużo prób, spróbuj za chwilę'
        : response.status === 401 || response.status === 403
          ? 'Sesja wygasła, zaloguj się ponownie'
          : `Błąd serwera (${response.status})`);
    throw new ApiError(message, response.status, data?.fields ?? {});
  }
  return data;
}

function safeJson(text) {
  try {
    return JSON.parse(text);
  } catch {
    return null;
  }
}

async function signIn(path, body) {
  const response = await send(path, { method: 'POST', body });
  tokens = tokensFromResponse(response);
  await saveTokens(tokens);
  return tokens;
}

export const api = {
  login: (email, password) => signIn('/api/v1/auth/login', { email, password }),
  register: (email, password, phoneNumber) =>
    signIn('/api/v1/auth/register', { email, password, phoneNumber }),

  /** Unieważnia refresh token na serwerze; błąd sieci nie blokuje wylogowania na telefonie. */
  logout: async () => {
    const refreshToken = tokens?.refreshToken;
    tokens = null;
    await clearSession();
    if (refreshToken) {
      try {
        await send('/api/v1/auth/logout', { method: 'POST', body: { refreshToken } });
      } catch {
        // Serwer niedostępny – refresh token wygaśnie sam.
      }
    }
  },

  me: () => authorized('/api/v1/users/me'),
  updateMe: (phoneNumber) => authorized('/api/v1/users/me', { method: 'PUT', body: { phoneNumber } }),

  contacts: async () => {
    const page = await authorized('/api/v1/contacts?size=200&sort=name');
    return page?.content ?? [];
  },
  createContact: (contact) => authorized('/api/v1/contacts', { method: 'POST', body: contact }),
  updateContact: (id, contact) => authorized(`/api/v1/contacts/${id}`, { method: 'PUT', body: contact }),
  deleteContact: (id) => authorized(`/api/v1/contacts/${id}`, { method: 'DELETE' }),

  keywords: () => authorized('/api/v1/keywords/get'),
  createKeyword: (keyword, level) =>
    authorized('/api/v1/keywords/create', { method: 'POST', body: { keyword, level } }),
  deleteKeyword: (id) => authorized(`/api/v1/keywords/${id}`, { method: 'DELETE' }),
};
