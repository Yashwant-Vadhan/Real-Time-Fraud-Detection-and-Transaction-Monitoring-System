import type { PageParams, RiskClassification } from './common';

export interface AdminAnalyticsSummaryResponse {
  readonly totalTransactions: number;
  readonly approved: number;
  readonly flagged: number;
  readonly blocked: number;
  readonly normal: number;
  readonly suspicious: number;
  readonly highRisk: number;
  readonly openAlerts: number;
  readonly confirmedFraud: number;
  readonly falsePositive: number;
}

export interface RiskDistributionPoint {
  readonly classification: RiskClassification;
  readonly count: number;
}

export interface AdminTrendPoint {
  readonly date: string;
  readonly total: number;
  readonly normal: number;
  readonly suspicious: number;
  readonly highRisk: number;
}

export interface DateRangeParams {
  readonly from?: string;
  readonly to?: string;
}

export interface AuditLogItem {
  readonly id: number;
  readonly actorUserId: string | null;
  readonly actorEmail: string | null;
  readonly actorRole: string | null;
  readonly action: string;
  readonly entityType: string | null;
  readonly entityId: string | null;
  readonly details: Readonly<Record<string, unknown>> | null;
  readonly createdAt: string;
}

export interface AuditLogFilters extends PageParams {
  readonly actor?: string;
  readonly action?: string;
  readonly entityType?: string;
  readonly from?: string;
  readonly to?: string;
}
