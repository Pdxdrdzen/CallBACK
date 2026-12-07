export const API_URL = process.env.EXPO_PUBLIC_API_URL ?? 'http://localhost:8080';

export class ApiError extends Error {
  constructor(message, status, fields = {}) {
    super(message);
    this.status = status;
    this.fields = fields;
  }

  get unauthorized() {
    return this.status === 401 || this.status === 403;
  }
}

async function request(path, { method = 'GET', body, token } = {}) {
  let response;
  try {
    response = await fetch(`${API_URL}${path}`, {
      method,
      headers: {
        'Content-Type': 'application/json',
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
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
      (response.status === 401 || response.status === 403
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

export const api = {
  login: (email, password) =>
    request('/api/v1/auth/login', { method: 'POST', body: { email, password } }),
  register: (email, password, phoneNumber) =>
    request('/api/v1/auth/register', { method: 'POST', body: { email, password, phoneNumber } }),

  me: (token) => request('/api/v1/users/me', { token }),
  updateMe: (token, phoneNumber) =>
    request('/api/v1/users/me', { method: 'PUT', body: { phoneNumber }, token }),

  contacts: async (token) => {
    const page = await request('/api/v1/contacts?size=200&sort=name', { token });
    return page?.content ?? [];
  },
  createContact: (token, contact) =>
    request('/api/v1/contacts', { method: 'POST', body: contact, token }),
  updateContact: (token, id, contact) =>
    request(`/api/v1/contacts/${id}`, { method: 'PUT', body: contact, token }),
  deleteContact: (token, id) =>
    request(`/api/v1/contacts/${id}`, { method: 'DELETE', token }),

  keywords: (token) => request('/api/v1/keywords', { token }),
  createKeyword: (token, keyword, level) =>
    request('/api/v1/keywords', { method: 'POST', body: { keyword, level }, token }),
  deleteKeyword: (token, id) =>
    request(`/api/v1/keywords/${id}`, { method: 'DELETE', token }),
};
