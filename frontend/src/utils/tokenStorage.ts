const TOKEN_STORAGE_KEY = 'fraud_detection_access_token';

type UnauthorizedListener = () => void;

const unauthorizedListeners = new Set<UnauthorizedListener>();

/** Reads the JWT access token from sessionStorage (D-03; never localStorage). */
export function getStoredToken(): string | null {
  try {
    return window.sessionStorage.getItem(TOKEN_STORAGE_KEY);
  } catch {
    return null;
  }
}

/** Saves the JWT access token in sessionStorage. */
export function setStoredToken(token: string): void {
  window.sessionStorage.setItem(TOKEN_STORAGE_KEY, token);
}

/** Removes the JWT access token from sessionStorage. */
export function clearStoredToken(): void {
  try {
    window.sessionStorage.removeItem(TOKEN_STORAGE_KEY);
  } catch {
    // Ignore storage unavailability
  }
}

/** Subscribes to 401 unauthorized events triggered by the API client interceptor. */
export function onUnauthorized(listener: UnauthorizedListener): () => void {
  unauthorizedListeners.add(listener);
  return () => {
    unauthorizedListeners.delete(listener);
  };
}

/** Clears the stored token and notifies subscribers. */
export function handleUnauthorizedSession(): void {
  clearStoredToken();
  for (const listener of unauthorizedListeners) {
    listener();
  }
}
