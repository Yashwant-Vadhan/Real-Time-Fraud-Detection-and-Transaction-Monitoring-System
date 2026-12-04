import type { RuleCode } from './common';
import type { TransactionResponse } from './transaction';

export type AutoSimulationState = 'IDLE' | 'RUNNING' | 'COMPLETED' | 'STOPPED';

export interface SimulatorLimitsResponse {
  readonly maxAutoCount: number;
  readonly minIntervalSeconds: number;
  readonly maxIntervalSeconds: number;
  readonly defaultCount: number;
  readonly defaultIntervalSeconds: number;
  readonly maxScenarioTransactions: number;
  readonly simulatedCap: number;
  readonly simulatedUsed: number;
}

export interface StartAutoSimulationRequest {
  readonly count: number;
  readonly intervalSeconds: number;
}

export interface AutoSimulationStatusResponse {
  readonly state: AutoSimulationState;
  readonly requested: number;
  readonly generated: number;
  readonly intervalSeconds: number;
  readonly startedAt: string | null;
  readonly finishedAt: string | null;
  readonly lastError: string | null;
}

export interface FraudScenarioCatalogItem {
  readonly code: string;
  readonly name: string;
  readonly description: string;
  readonly expectedRules: readonly RuleCode[];
}

export interface ScenarioRunResponse {
  readonly scenarioCode: string;
  readonly transactions: readonly TransactionResponse[];
  readonly expectedRules: readonly RuleCode[];
  readonly triggeredRules: readonly RuleCode[];
  readonly expectedRulesTriggered: boolean;
  readonly notes: string;
}
