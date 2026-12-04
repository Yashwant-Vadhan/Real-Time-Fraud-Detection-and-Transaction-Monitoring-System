import type { PageParams, RiskClassification } from './common';
import type { TransactionResponse } from './transaction';

export interface CustomerProfileResponse {
  readonly customerId: string;
  readonly name: string;
  readonly email: string;
  readonly registeredLocation: string;
  readonly memberSince: string;
}

export interface CustomerOverviewTotals {
  readonly total: number;
  readonly approved: number;
  readonly flagged: number;
  readonly blocked: number;
}

export interface CustomerTrendPoint {
  readonly date: string;
  readonly count: number;
  readonly amount: number;
}

export interface CustomerOverviewResponse {
  readonly totals: CustomerOverviewTotals;
  readonly riskDistribution: readonly {
    readonly classification: RiskClassification;
    readonly count: number;
  }[];
  readonly totalApprovedAmount: number;
  readonly trend: readonly CustomerTrendPoint[];
  readonly recentTransactions: readonly TransactionResponse[];
  readonly unreadNotifications: number;
  readonly openAlerts: number;
}

export interface AdminCustomerListItem {
  readonly id: string;
  readonly name: string;
  readonly email: string;
  readonly registeredLocation: string;
  readonly enabled: boolean;
  readonly createdAt: string;
  readonly transactionCount: number;
  readonly alertCount: number;
}

export interface AdminCustomerDetailResponse extends AdminCustomerListItem {
  readonly lastLoginAt: string | null;
  readonly stats: {
    readonly byClassification: {
      readonly normal: number;
      readonly suspicious: number;
      readonly highRisk: number;
    };
    readonly byStatus: {
      readonly approved: number;
      readonly flagged: number;
      readonly blocked: number;
    };
    readonly totalApprovedAmount: number;
  };
}

export interface AdminCustomerFilters extends PageParams {
  readonly q?: string;
  readonly enabled?: boolean;
}

export interface UpdateCustomerStatusRequest {
  readonly enabled: boolean;
}
