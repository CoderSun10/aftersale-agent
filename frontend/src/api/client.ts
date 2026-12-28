const API_BASE = import.meta.env.VITE_API_BASE_URL || '/api';
const TOKEN_KEY = 'aftersale_token';

export class ApiError extends Error {
  code: string;
  status: number;

  constructor(code: string, message: string, status: number) {
    super(message);
    this.code = code;
    this.status = status;
  }
}

export function getToken() {
  return localStorage.getItem(TOKEN_KEY) || '';
}

export function setToken(token: string) {
  if (token) {
    localStorage.setItem(TOKEN_KEY, token);
  } else {
    localStorage.removeItem(TOKEN_KEY);
  }
}

export async function api<T>(path: string, options: {
  method?: string;
  body?: unknown;
  query?: Record<string, string | number | undefined | null>;
} = {}): Promise<T> {
  const url = new URL(API_BASE + path, window.location.origin);
  Object.entries(options.query || {}).forEach(([key, value]) => {
    if (value !== undefined && value !== null && String(value) !== '') {
      url.searchParams.set(key, String(value));
    }
  });
  const headers: Record<string, string> = {};
  if (options.body !== undefined) {
    headers['content-type'] = 'application/json; charset=utf-8';
  }
  const token = getToken();
  if (token) {
    headers.authorization = `Bearer ${token}`;
  }
  const response = await fetch(url.toString(), {
    method: options.method || 'GET',
    headers,
    body: options.body === undefined ? undefined : JSON.stringify(options.body)
  });
  const text = await response.text();
  let data: unknown = null;
  if (text) {
    try {
      data = JSON.parse(text);
    } catch {
      data = null;
    }
  }
  if (!response.ok) {
    const errorBody = data as { code?: string; message?: string } | null;
    if (response.status === 401) {
      setToken('');
    }
    throw new ApiError(errorBody?.code || 'INTERNAL_ERROR', errorBody?.message || '系统暂时无法完成，请稍后再试', response.status);
  }
  return data as T;
}

export function errorMessage(error: unknown, fallback = '系统暂时无法完成，请稍后再试') {
  if (error instanceof ApiError) return error.message;
  return fallback;
}
