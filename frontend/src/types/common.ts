export type UserRole = 'CUSTOMER' | 'ADMIN';

export type TransactionType = 'UPI' | 'CARD';

export type TransactionStatus = 'APPROVED' | 'FLAGGED' | 'BLOCKED';

export type RiskClassification = 'NORMAL' | 'SUSPICIOUS' | 'HIGH_RISK';

export type TransactionSource = 'MANUAL' | 'AUTO_SIMULATION' | 'FRAUD_SCENARIO';

export type AlertSeverity = 'STANDARD' | 'URGENT';

export type InvestigationStatus = 'UNDER_INVESTIGATION' | 'CONFIRMED_FRAUD' | 'FALSE_POSITIVE';

export type NotificationType = 'ALERT_SUSPICIOUS' | 'ALERT_HIGH_RISK';

export type RuleCode =
  'HIGH_VALUE' | 'REPEATED_TXN' | 'UNUSUAL_SPENDING' | 'UNUSUAL_LOCATION' | 'HIGH_FREQUENCY';

export type ErrorCode =
  | 'VALIDATION_ERROR'
  | 'MALFORMED_REQUEST'
  | 'UNAUTHENTICATED'
  | 'INVALID_CREDENTIALS'
  | 'FORBIDDEN'
  | 'NOT_FOUND'
  | 'EMAIL_ALREADY_REGISTERED'
  | 'CONFIG_VERSION_CONFLICT'
  | 'INVALID_STATUS_TRANSITION'
  | 'SIMULATION_ALREADY_RUNNING'
  | 'SIMULATION_CAPACITY_REACHED'
  | 'SIMULATION_CAP_REACHED'
  | 'SCENARIO_NOT_READY'
  | 'ACCOUNT_LOCKED'
  | 'INTERNAL_ERROR'
  | 'PROCESSING_BUSY';

export interface FieldError {
  readonly field: string;
  readonly message: string;
}

export interface ApiProblem {
  readonly type: string;
  readonly title: string;
  readonly status: number;
  readonly code: ErrorCode | string;
  readonly detail: string;
  readonly instance: string;
  readonly timestamp: string;
  readonly requestId: string;
  readonly errors: readonly FieldError[];
}

export interface PageResponse<T> {
  readonly content: readonly T[];
  readonly page: number;
  readonly size: number;
  readonly totalElements: number;
  readonly totalPages: number;
}

export interface PageParams {
  readonly page?: number;
  readonly size?: number;
  readonly sort?: string;
}
