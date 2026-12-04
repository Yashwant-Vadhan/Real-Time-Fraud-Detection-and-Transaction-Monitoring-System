import type {
  AlertSeverity,
  InvestigationStatus,
  NotificationType,
  PageParams,
  RiskClassification,
  TransactionStatus,
} from './common';
import type { AdminTransactionDetailResponse, CustomerRiskAssessmentView } from './transaction';

export interface CustomerAlertTransactionSummary {
  readonly amount: number;
  readonly merchantName: string;
  readonly transactionTimestamp: string;
  readonly status: TransactionStatus;
}

export interface CustomerAlertListItem {
  readonly id: string;
  readonly transactionId: string;
  readonly riskScore: number;
  readonly riskClassification: RiskClassification;
  readonly severity: AlertSeverity;
  readonly investigationStatus: InvestigationStatus;
  readonly createdAt: string;
  readonly transaction: CustomerAlertTransactionSummary;
}

export interface CustomerAlertDetailResponse extends CustomerAlertListItem {
  readonly riskAssessment: CustomerRiskAssessmentView;
}

export interface AdminAlertListItem {
  readonly id: string;
  readonly transactionId: string;
  readonly customerId: string;
  readonly customerName: string;
  readonly riskScore: number;
  readonly riskClassification: RiskClassification;
  readonly severity: AlertSeverity;
  readonly investigationStatus: InvestigationStatus;
  readonly createdAt: string;
}

export interface ActorSummary {
  readonly id: string;
  readonly name: string;
}

export interface InvestigationNoteView {
  readonly id: string;
  readonly author: ActorSummary;
  readonly note: string;
  readonly createdAt: string;
}

export interface InvestigationStatusHistoryView {
  readonly fromStatus: InvestigationStatus | null;
  readonly toStatus: InvestigationStatus;
  readonly changedBy: ActorSummary | null;
  readonly comment: string | null;
  readonly changedAt: string;
}

export interface FraudCaseSummary {
  readonly id: string;
  readonly caseNumber: number;
  readonly status: InvestigationStatus;
  readonly finalFindings: string;
  readonly decidedBy: ActorSummary | string;
  readonly decidedAt: string;
}

export interface AdminAlertDetailResponse {
  readonly alert: AdminAlertListItem;
  readonly transaction: AdminTransactionDetailResponse;
  readonly customer: {
    readonly id: string;
    readonly name: string;
    readonly email: string;
    readonly registeredLocation: string;
    readonly totalTransactions: number;
  };
  readonly notes: readonly InvestigationNoteView[];
  readonly statusHistory: readonly InvestigationStatusHistoryView[];
  readonly case: FraudCaseSummary | null;
}

export interface AddNoteRequest {
  readonly note: string;
}

export interface ChangeAlertStatusRequest {
  readonly status: InvestigationStatus;
  readonly findings?: string;
  readonly reason?: string;
}

export interface FraudCaseListItem {
  readonly id: string;
  readonly caseNumber: number;
  readonly alertId: string;
  readonly transactionId: string;
  readonly customerId: string;
  readonly customerName: string;
  readonly status: InvestigationStatus;
  readonly decidedBy: ActorSummary | string;
  readonly decidedAt: string;
}

export interface FraudCaseDetailResponse {
  readonly case: FraudCaseSummary;
  readonly alert: AdminAlertListItem;
  readonly transaction: AdminTransactionDetailResponse;
  readonly notes: readonly InvestigationNoteView[];
  readonly statusHistory: readonly InvestigationStatusHistoryView[];
}

export interface NotificationItem {
  readonly id: string;
  readonly type: NotificationType;
  readonly title: string;
  readonly message: string;
  readonly transactionId: string;
  readonly alertId: string;
  readonly read: boolean;
  readonly createdAt: string;
}

export interface CustomerAlertFilters extends PageParams {
  readonly investigationStatus?: InvestigationStatus;
}

export interface AdminAlertFilters extends PageParams {
  readonly investigationStatus?: InvestigationStatus;
  readonly riskClassification?: RiskClassification;
  readonly customerId?: string;
  readonly from?: string;
  readonly to?: string;
}

export interface FraudCaseFilters extends PageParams {
  readonly status?: InvestigationStatus;
  readonly from?: string;
  readonly to?: string;
}

export interface NotificationFilters extends PageParams {
  readonly unreadOnly?: boolean;
}
