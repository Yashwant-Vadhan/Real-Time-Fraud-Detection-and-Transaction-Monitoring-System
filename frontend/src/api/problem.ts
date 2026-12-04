import axios from 'axios';
import type { ApiProblem, FieldError } from '../types';

/**
 * Typed error thrown by the API client carrying the parsed RFC 7807 Problem Details payload.
 */
export class ApiError extends Error {
  readonly problem: ApiProblem;

  constructor(problem: ApiProblem) {
    super(problem.detail || problem.title || 'Request failed');
    this.name = 'ApiError';
    this.problem = problem;
  }

  get status(): number {
    return this.problem.status;
  }

  get code(): string {
    return this.problem.code;
  }

  get fieldErrors(): Record<string, string> {
    const map: Record<string, string> = {};
    for (const item of this.problem.errors) {
      if (!(item.field in map)) {
        map[item.field] = item.message;
      }
    }
    return map;
  }
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function readString(obj: Record<string, unknown>, key: string, fallback = ''): string {
  const value = obj[key];
  return typeof value === 'string' ? value : fallback;
}

function readNumber(obj: Record<string, unknown>, key: string, fallback: number): number {
  const value = obj[key];
  return typeof value === 'number' ? value : fallback;
}

function parseFieldErrors(value: unknown): readonly FieldError[] {
  if (!Array.isArray(value)) {
    return [];
  }
  const parsed: FieldError[] = [];
  for (const item of value) {
    if (isRecord(item) && typeof item.field === 'string' && typeof item.message === 'string') {
      parsed.push({ field: item.field, message: item.message });
    }
  }
  return parsed;
}

/** Parses an Axios or unknown error into a structured RFC 7807 ApiError. */
export function parseApiError(error: unknown): ApiError {
  if (error instanceof ApiError) {
    return error;
  }

  if (axios.isAxiosError(error)) {
    const status = error.response?.status ?? 0;
    const data: unknown = error.response?.data;
    if (isRecord(data)) {
      return new ApiError({
        type: readString(data, 'type', 'about:blank'),
        title: readString(data, 'title', 'Request failed'),
        status: readNumber(data, 'status', status),
        code: readString(data, 'code', status === 0 ? 'NETWORK_ERROR' : 'INTERNAL_ERROR'),
        detail: readString(
          data,
          'detail',
          status === 0
            ? 'Unable to reach the server. Please check your connection.'
            : 'Request failed.',
        ),
        instance: readString(data, 'instance'),
        timestamp: readString(data, 'timestamp'),
        requestId: readString(data, 'requestId'),
        errors: parseFieldErrors(data.errors),
      });
    }

    return new ApiError({
      type: 'about:blank',
      title: status === 0 ? 'Network error' : 'Request failed',
      status,
      code: status === 0 ? 'NETWORK_ERROR' : 'INTERNAL_ERROR',
      detail:
        status === 0
          ? 'Unable to reach the server. Please verify the backend is running.'
          : error.message || 'Request failed.',
      instance: '',
      timestamp: '',
      requestId: '',
      errors: [],
    });
  }

  return new ApiError({
    type: 'about:blank',
    title: 'Unexpected error',
    status: 0,
    code: 'INTERNAL_ERROR',
    detail: error instanceof Error ? error.message : 'An unexpected error occurred.',
    instance: '',
    timestamp: '',
    requestId: '',
    errors: [],
  });
}

/** Extracts a field-name-to-message lookup map from any caught error. */
export function toFieldErrorMap(error: unknown): Record<string, string> {
  return parseApiError(error).fieldErrors;
}

/** Extracts a clean user-facing error message from any caught error. */
export function getErrorMessage(error: unknown): string {
  return parseApiError(error).problem.detail;
}
