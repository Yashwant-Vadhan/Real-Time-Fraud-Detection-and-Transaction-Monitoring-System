/**
 * Returns the configured API base URL (empty string in local dev so Vite proxies /api to localhost:8080).
 */
export function getApiBaseUrl(): string {
  const configured = import.meta.env.VITE_API_BASE_URL?.trim() ?? '';
  return configured.endsWith('/') ? configured.slice(0, -1) : configured;
}
