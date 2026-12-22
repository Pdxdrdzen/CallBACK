import CallbackSensors from '../modules/callback-sensors';
import { API_URL } from './config';
import { clearLocalState } from './session';

export { API_URL };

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

// --- Sesja (P1-9, od P1-10 w module natywnym) ------------------------------------------------
// Tokeny trzyma i odświeża moduł natywny: zdarzenia wysyła on sam, także przy zamkniętej aplikacji,
// a refresh token jest jednorazowy, więc może go używać tylko jedno miejsce (P1-8). Moduł odświeża
// pod blokadą, więc równoległe żądania z JS nie zużyją tego samego tokenu dwa razy.

let onExpired = () => {};

/** Wywoływane, gdy refresh token przestał działać – aplikacja wraca do ekranu logowania. */
export function onSessionExpired(callback) {
  onExpired = callback;
}

/** Czy na telefonie jest zalogowane konto. */
export function hasSession() {
  return CallbackSensors.hasSession();
}

/** @param rejectedToken token odrzucony przez serwer (401) – wymusza odświeżenie. */
async function accessToken(rejectedToken = null) {
  let token;
  try {
    token = await CallbackSensors.getAccessToken(rejectedToken);
  } catch {
    throw new ApiError('Brak połączenia. Sprawdź internet i spróbuj ponownie.', 0);
  }
  if (!token) {
    await clearLocalState();
    onExpired();
    throw new ApiError('Sesja wygasła. Zaloguj się ponownie.', 401);
  }
  return token;
}

async function authorized(path, options = {}) {
  const token = await accessToken();
  try {
    return await send(path, { ...options, accessToken: token });
  } catch (e) {
    // Access token mógł wygasnąć mimo zapasu (uśpiony telefon) – jedno odświeżenie i ponowienie.
    if (e.status !== 401) throw e;
    return send(path, { ...options, accessToken: await accessToken(token) });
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
    throw new ApiError('Brak połączenia. Sprawdź internet i spróbuj ponownie.', 0);
  }

  if (response.status === 204) return null;

  const text = await response.text();
  const data = text ? safeJson(text) : null;

  if (!response.ok) {
    const message =
      data?.message ??
      (response.status === 429
        ? 'Za dużo prób. Spróbuj ponownie za chwilę.'
        : response.status === 401 || response.status === 403
          ? 'Sesja wygasła. Zaloguj się ponownie.'
          : 'Coś poszło nie tak. Spróbuj ponownie za chwilę.');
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
  await CallbackSensors.setSession(API_URL, response.accessToken, response.refreshToken, response.expiresIn ?? 900);
}

export const api = {
  login: (email, password) => signIn('/api/v1/auth/login', { email, password }),
  sendPhoneCode: (phoneNumber) => send('/api/v1/auth/phone/code', { method: 'POST', body: { phoneNumber } }),
  verifyPhoneCode: (phoneNumber, code) =>
    send('/api/v1/auth/phone/verify', { method: 'POST', body: { phoneNumber, code } }),
  register: (email, password, verificationToken) =>
    signIn('/api/v1/auth/register', { email, password, verificationToken }),

  /**
   * Usuwa sesję i bufor niewysłanych zdarzeń z telefonu, potem unieważnia refresh token na serwerze;
   * błąd sieci nie blokuje wylogowania na telefonie.
   */
  logout: async () => {
    const refreshToken = await CallbackSensors.clearSession();
    await clearLocalState();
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

  // P1-11: reguły powiadomień per poziom
  notificationRules: () => authorized('/api/v1/notification-rules'),
  updateNotificationRule: (level, rule) =>
    authorized(`/api/v1/notification-rules/${level}`, { method: 'PUT', body: rule }),
  resetNotificationRule: (level) => authorized(`/api/v1/notification-rules/${level}`, { method: 'DELETE' }),

  // P1-12: otwarte przypomnienia i odpowiedź (YES / NO / CALLED_BACK)
  reminders: () => authorized('/api/v1/reminders'),
  answerReminder: (id, answer) => authorized(`/api/v1/reminders/${id}/answer`, { method: 'POST', body: { answer } }),

  keywords: () => authorized('/api/v1/keywords/get'),
  createKeyword: (keyword, level) =>
    authorized('/api/v1/keywords/create', { method: 'POST', body: { keyword, level } }),
  deleteKeyword: (id) => authorized(`/api/v1/keywords/${id}`, { method: 'DELETE' }),
};
