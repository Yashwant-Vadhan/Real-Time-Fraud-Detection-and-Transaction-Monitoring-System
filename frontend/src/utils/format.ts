const INR_FORMATTER = new Intl.NumberFormat('en-IN', {
  style: 'currency',
  currency: 'INR',
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
});

const DATE_TIME_FORMATTER = new Intl.DateTimeFormat('en-IN', {
  dateStyle: 'medium',
  timeStyle: 'short',
});

const DATE_FORMATTER = new Intl.DateTimeFormat('en-IN', {
  dateStyle: 'medium',
});

/** Formats a numeric INR amount using en-IN grouping and two decimal places. */
export function formatInr(amount: number | string | null | undefined): string {
  if (amount === null || amount === undefined || amount === '') {
    return '—';
  }
  const numeric = typeof amount === 'number' ? amount : Number(amount);
  if (Number.isNaN(numeric)) {
    return '—';
  }
  return INR_FORMATTER.format(numeric);
}

/** Formats a UTC ISO-8601 instant in the user's local timezone. */
export function formatDateTime(isoInstant: string | null | undefined): string {
  if (!isoInstant) {
    return '—';
  }
  const date = new Date(isoInstant);
  if (Number.isNaN(date.getTime())) {
    return '—';
  }
  return DATE_TIME_FORMATTER.format(date);
}

/** Formats a date or UTC ISO-8601 instant as a localized calendar date. */
export function formatDate(isoDateOrInstant: string | null | undefined): string {
  if (!isoDateOrInstant) {
    return '—';
  }
  const date = new Date(isoDateOrInstant);
  if (Number.isNaN(date.getTime())) {
    return '—';
  }
  return DATE_FORMATTER.format(date);
}

/** Formats a numeric fraud case sequence as FC-000001 per DESIGN section 5.2. */
export function formatCaseNumber(caseNumber: number): string {
  return `FC-${String(caseNumber).padStart(6, '0')}`;
}

/** Converts a local datetime-local or YYYY-MM-DD value to an ISO-8601 UTC instant. */
export function toIsoInstant(localValue: string, endOfDay = false): string | undefined {
  const trimmed = localValue.trim();
  if (!trimmed) {
    return undefined;
  }
  const normalized =
    trimmed.length === 10 ? `${trimmed}T${endOfDay ? '23:59:59.999' : '00:00:00.000'}` : trimmed;
  const date = new Date(normalized);
  if (Number.isNaN(date.getTime())) {
    return undefined;
  }
  return date.toISOString();
}
