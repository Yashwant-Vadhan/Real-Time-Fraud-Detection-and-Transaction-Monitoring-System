import axios, { type AxiosError } from 'axios';
import { getApiBaseUrl } from '../utils/env';
import { getStoredToken, handleUnauthorizedSession } from '../utils/tokenStorage';
import { parseApiError } from './problem';

/**
 * Single shared Axios instance (TECH_RULES §5.5).
 * Injects Authorization: Bearer from sessionStorage, handles 401 by clearing the session
 * and redirecting to /login, and normalizes every failure into a typed RFC 7807 ApiError.
 */
export const apiClient = axios.create({
  baseURL: `${getApiBaseUrl()}/api/v1`,
  headers: {
    'Content-Type': 'application/json',
  },
});

apiClient.interceptors.request.use((config) => {
  const token = getStoredToken();
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

apiClient.interceptors.response.use(
  (response) => response,
  (error: AxiosError) => {
    const status = error.response?.status;
    const requestUrl = error.config?.url ?? '';
    const isAuthCredentialAttempt =
      requestUrl.endsWith('/auth/login') || requestUrl.endsWith('/auth/register');

    if (status === 401 && !isAuthCredentialAttempt) {
      handleUnauthorizedSession();
      if (typeof window !== 'undefined' && window.location.pathname !== '/login') {
        window.location.assign('/login');
      }
    }

    return Promise.reject(parseApiError(error));
  },
);

/** Removes empty/undefined query params so URLs remain clean. */
export function cleanParams(params?: object): Record<string, string | number | boolean> {
  if (!params) {
    return {};
  }
  const cleaned: Record<string, string | number | boolean> = {};
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== null && value !== '') {
      cleaned[key] = value as string | number | boolean;
    }
  }
  return cleaned;
}
