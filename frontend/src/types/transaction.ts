import type {
  PageParams,
  RiskClassification,
  RuleCode,
  TransactionSource,
  TransactionStatus,
  TransactionType,
} from './common';

export interface ManualTransactionRequest {
  readonly amount: number;
  readonly merchantName: string;
  readonly transactionType: TransactionType;
  readonly location: string;
}

export interface TriggeredRuleCustomerView {
  readonly ruleCode: RuleCode;
  readonly ruleName: string;
  readonly customerSummary: string;
}

export interface TriggeredRuleAdminView extends TriggeredRuleCustomerView {
  readonly weight: number;
  readonly contribution: number;
  readonly reason: string;
  readonly evidence: Readonly<Record<string, unknown>>;
}

export interface CustomerRiskAssessmentView {
  readonly riskScore: number;
  readonly classification: RiskClassification;
  readonly triggeredRules: readonly TriggeredRuleCustomerView[];
  readonly assessedAt: string;
}

export interface ConfigSnapshotRule {
  readonly enabled: boolean;
  readonly weight: number;
  readonly params: Readonly<Record<string, unknown>>;
}

export interface ConfigSnapshot {
  readonly rules: Readonly<Record<string, ConfigSnapshotRule>>;
  readonly thresholds: {
    readonly suspiciousMin: number;
    readonly highRiskMin: number;
  };
}

export interface AdminRiskAssessmentView {
  readonly riskScore: number;
  readonly rawScore: number;
  readonly classification: RiskClassification;
  readonly explanation: string;
  readonly triggeredRules: readonly TriggeredRuleAdminView[];
  readonly assessedAt: string;
  readonly configSnapshot: ConfigSnapshot;
}

export interface TransactionResponse {
  readonly id: string;
  readonly customerId: string;
  readonly customerName?: string;
  readonly amount: number;
  readonly currency: 'INR';
  readonly merchantName: string;
  readonly transactionType: TransactionType;
  readonly location: string;
  readonly transactionTimestamp: string;
  readonly status: TransactionStatus;
  readonly riskScore: number;
  readonly riskClassification: RiskClassification;
  readonly source: TransactionSource;
}

export interface CustomerTransactionDetailResponse extends TransactionResponse {
  readonly riskAssessment: CustomerRiskAssessmentView;
  readonly alertId: string | null;
}

export interface AdminTransactionDetailResponse extends TransactionResponse {
  readonly riskAssessment: AdminRiskAssessmentView;
  readonly alertId: string | null;
}

export interface CustomerTransactionFilters extends PageParams {
  readonly status?: TransactionStatus;
  readonly riskClassification?: RiskClassification;
  readonly transactionType?: TransactionType;
  readonly from?: string;
  readonly to?: string;
}

export interface AdminTransactionFilters extends CustomerTransactionFilters {
  readonly q?: string;
  readonly customerId?: string;
}
