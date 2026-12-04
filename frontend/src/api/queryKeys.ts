import type {
  AdminAlertFilters,
  AdminCustomerFilters,
  AdminTransactionFilters,
  AuditLogFilters,
  CustomerAlertFilters,
  CustomerTransactionFilters,
  DateRangeParams,
  FraudCaseFilters,
  NotificationFilters,
} from '../types';

export const queryKeys = {
  auth: {
    me: ['auth', 'me'] as const,
  },
  reference: {
    locations: ['reference', 'locations'] as const,
  },
  customer: {
    profile: ['customer', 'profile'] as const,
    overview: ['customer', 'overview'] as const,
    transactions: (filters?: CustomerTransactionFilters) =>
      ['customer', 'transactions', filters ?? {}] as const,
    transactionDetail: (id: string) => ['customer', 'transactions', id] as const,
    alerts: (filters?: CustomerAlertFilters) => ['customer', 'alerts', filters ?? {}] as const,
    alertDetail: (id: string) => ['customer', 'alerts', id] as const,
    notifications: (filters?: NotificationFilters) =>
      ['customer', 'notifications', filters ?? {}] as const,
  },
  simulator: {
    limits: ['simulator', 'limits'] as const,
    autoStatus: ['simulator', 'auto', 'status'] as const,
    scenarios: ['simulator', 'scenarios'] as const,
  },
  admin: {
    analyticsSummary: (range?: DateRangeParams) =>
      ['admin', 'analytics', 'summary', range ?? {}] as const,
    riskDistribution: (range?: DateRangeParams) =>
      ['admin', 'analytics', 'risk-distribution', range ?? {}] as const,
    trend: (days: number) => ['admin', 'analytics', 'trend', days] as const,
    transactions: (filters?: AdminTransactionFilters) =>
      ['admin', 'transactions', filters ?? {}] as const,
    transactionDetail: (id: string) => ['admin', 'transactions', id] as const,
    alerts: (filters?: AdminAlertFilters) => ['admin', 'alerts', filters ?? {}] as const,
    alertDetail: (id: string) => ['admin', 'alerts', id] as const,
    cases: (filters?: FraudCaseFilters) => ['admin', 'cases', filters ?? {}] as const,
    caseDetail: (id: string) => ['admin', 'cases', id] as const,
    customers: (filters?: AdminCustomerFilters) => ['admin', 'customers', filters ?? {}] as const,
    customerDetail: (id: string) => ['admin', 'customers', id] as const,
    customerTransactions: (id: string, filters?: CustomerTransactionFilters) =>
      ['admin', 'customers', id, 'transactions', filters ?? {}] as const,
    rules: ['admin', 'rules'] as const,
    auditLogs: (filters?: AuditLogFilters) => ['admin', 'audit-logs', filters ?? {}] as const,
  },
} as const;
