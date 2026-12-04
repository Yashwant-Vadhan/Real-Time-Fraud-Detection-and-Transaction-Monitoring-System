import type { RuleCode } from './common';

export interface RuleConfigView {
  readonly ruleCode: RuleCode;
  readonly name: string;
  readonly description: string;
  readonly enabled: boolean;
  readonly weight: number;
  readonly params: Readonly<Record<string, number>>;
  readonly version: number;
  readonly updatedAt: string;
  readonly updatedBy: string | null;
}

export interface ClassificationThresholdsView {
  readonly suspiciousMin: number;
  readonly highRiskMin: number;
  readonly version: number;
  readonly updatedAt: string;
  readonly updatedBy: string | null;
}

export interface RulesOverviewResponse {
  readonly rules: readonly RuleConfigView[];
  readonly classificationThresholds: ClassificationThresholdsView;
  readonly weightSum: number;
  readonly warnings: readonly string[];
}

export interface UpdateRuleRequest {
  readonly enabled: boolean;
  readonly weight: number;
  readonly params: Readonly<Record<string, number>>;
  readonly version: number;
}

export interface UpdateRuleResponse {
  readonly rule: RuleConfigView;
  readonly warnings: readonly string[];
}

export interface UpdateThresholdsRequest {
  readonly suspiciousMin: number;
  readonly highRiskMin: number;
  readonly version: number;
}
