import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, AlertTriangle, CheckCircle2, Play, ShieldAlert, Zap } from 'lucide-react';
import { useState } from 'react';
import { parseApiError, queryKeys, simulatorApi } from '../../../api';
import {
  Badge,
  Button,
  Card,
  EmptyState,
  ErrorState,
  RiskBadge,
  RiskScoreLabel,
  Skeleton,
  StatusBadge,
} from '../../../components/ui';
import { useToast } from '../../../hooks/useToast';
import type { RuleCode, ScenarioRunResponse } from '../../../types';
import { formatDateTime, formatInr } from '../../../utils/format';

const RULE_LABELS: Record<RuleCode, string> = {
  HIGH_VALUE: 'High Value',
  REPEATED_TXN: 'Repeated Txn',
  UNUSUAL_SPENDING: 'Unusual Spending',
  UNUSUAL_LOCATION: 'Unusual Location',
  HIGH_FREQUENCY: 'High Frequency',
};

function toScenarioErrorMessage(error: unknown): {
  title: string;
  message: string;
} {
  const apiError = parseApiError(error);
  if (apiError.code === 'SCENARIO_NOT_READY') {
    return {
      title: 'Scenario not ready yet',
      message:
        apiError.problem.detail ||
        'Recent activity in your window prevents this scenario from running cleanly. Please wait and retry.',
    };
  }
  if (apiError.code === 'SIMULATION_CAP_REACHED') {
    return {
      title: 'Simulation cap reached',
      message:
        apiError.problem.detail ||
        'You have reached your simulated transaction limit, or this scenario would exceed it.',
    };
  }
  return {
    title: 'Could not run scenario',
    message: apiError.problem.detail || apiError.message,
  };
}

export function FraudScenarioPanel() {
  const queryClient = useQueryClient();
  const { pushToast } = useToast();
  const [activeCode, setActiveCode] = useState<string | null>(null);
  const [lastResult, setLastResult] = useState<ScenarioRunResponse | null>(null);
  const [runError, setRunError] = useState<{ title: string; message: string } | null>(null);

  const scenariosQuery = useQuery({
    queryKey: queryKeys.simulator.scenarios,
    queryFn: simulatorApi.listScenarios,
  });

  const runMutation = useMutation({
    mutationFn: (scenarioCode: string) => simulatorApi.runScenario(scenarioCode),
    onMutate: (scenarioCode) => {
      setActiveCode(scenarioCode);
      setRunError(null);
    },
    onSuccess: (result) => {
      setLastResult(result);
      setRunError(null);
      void queryClient.invalidateQueries({ queryKey: queryKeys.simulator.limits });
      void queryClient.invalidateQueries({ queryKey: queryKeys.customer.overview });
      void queryClient.invalidateQueries({ queryKey: ['customer', 'transactions'] });
      void queryClient.invalidateQueries({ queryKey: ['customer', 'alerts'] });
      void queryClient.invalidateQueries({ queryKey: ['customer', 'notifications'] });

      if (result.expectedRulesTriggered) {
        pushToast(
          'success',
          `Scenario ${result.scenarioCode} completed (${result.transactions.length} transaction${result.transactions.length === 1 ? '' : 's'}).`,
        );
      } else {
        pushToast(
          'info',
          `Scenario ${result.scenarioCode} ran, but some expected rules did not trigger.`,
        );
      }
    },
    onError: (error: unknown) => {
      const parsed = toScenarioErrorMessage(error);
      setRunError(parsed);
      pushToast('error', parsed.message);
    },
    onSettled: () => {
      setActiveCode(null);
    },
  });

  if (scenariosQuery.isLoading) {
    return (
      <div className="grid gap-4 md:grid-cols-2">
        <Skeleton className="h-36 w-full" label="Loading fraud scenarios" />
        <Skeleton className="h-36 w-full" />
        <Skeleton className="h-36 w-full" />
        <Skeleton className="h-36 w-full" />
      </div>
    );
  }

  if (scenariosQuery.isError || !scenariosQuery.data) {
    return (
      <ErrorState
        title="Could not load fraud scenarios"
        message={parseApiError(scenariosQuery.error).problem.detail}
        onRetry={() => {
          void scenariosQuery.refetch();
        }}
      />
    );
  }

  return (
    <div className="space-y-6">
      {runError && (
        <div
          role="alert"
          className="flex items-start gap-3 rounded-base border border-high-risk/40 bg-high-risk-soft px-4 py-3 text-sm text-high-risk"
        >
          <AlertCircle className="mt-0.5 h-5 w-5 shrink-0" aria-hidden="true" />
          <div>
            <p className="font-semibold">{runError.title}</p>
            <p className="mt-0.5 text-xs opacity-95">{runError.message}</p>
          </div>
        </div>
      )}

      <div className="grid gap-4 md:grid-cols-2">
        {scenariosQuery.data.map((scenario) => {
          const isRunningThis = runMutation.isPending && activeCode === scenario.code;
          return (
            <Card key={scenario.code} title={scenario.name} description={scenario.description}>
              <div className="flex flex-col justify-between gap-4">
                <div className="space-y-1.5">
                  <p className="text-xs font-semibold uppercase tracking-wide text-text-muted">
                    Expected rules
                  </p>
                  <div className="flex flex-wrap gap-1.5">
                    {scenario.expectedRules.map((rule) => (
                      <Badge
                        key={rule}
                        tone="info"
                        icon={<Zap className="h-3 w-3" />}
                        label={RULE_LABELS[rule] ?? rule}
                      />
                    ))}
                  </div>
                </div>

                <div className="flex justify-end">
                  <Button
                    type="button"
                    size="sm"
                    loading={isRunningThis}
                    disabled={runMutation.isPending}
                    onClick={() => runMutation.mutate(scenario.code)}
                    icon={<Play className="h-3.5 w-3.5" />}
                  >
                    Run scenario
                  </Button>
                </div>
              </div>
            </Card>
          );
        })}
      </div>

      <div aria-live="polite">
        <Card
          title="Scenario result"
          description="Compares expected detection rules against the rules actually triggered by the pipeline."
        >
          {!lastResult ? (
            <EmptyState
              icon={<ShieldAlert className="h-8 w-8" />}
              title="No scenario run yet"
              description="Choose any fraud scenario above and click Run scenario to generate synthetic transactions and compare expected vs. triggered rules."
            />
          ) : (
            <div className="space-y-5">
              <div
                className={`flex items-start gap-3 rounded-base border px-4 py-3 text-sm ${
                  lastResult.expectedRulesTriggered
                    ? 'border-normal/40 bg-normal-soft text-normal'
                    : 'border-suspicious/40 bg-suspicious-soft text-suspicious'
                }`}
              >
                {lastResult.expectedRulesTriggered ? (
                  <CheckCircle2 className="mt-0.5 h-5 w-5 shrink-0" aria-hidden="true" />
                ) : (
                  <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0" aria-hidden="true" />
                )}
                <div>
                  <p className="font-semibold">
                    {lastResult.scenarioCode}:{' '}
                    {lastResult.expectedRulesTriggered
                      ? 'All expected rules triggered'
                      : 'Not all expected rules triggered'}
                  </p>
                  <p className="mt-0.5 text-xs opacity-90">{lastResult.notes}</p>
                </div>
              </div>

              <div className="grid gap-4 sm:grid-cols-2">
                <div className="rounded-base border border-border bg-background p-3.5">
                  <p className="mb-2 text-xs font-semibold uppercase tracking-wide text-text-muted">
                    Expected rules
                  </p>
                  <div className="flex flex-wrap gap-1.5">
                    {lastResult.expectedRules.map((rule) => {
                      const matched = lastResult.triggeredRules.includes(rule);
                      return (
                        <Badge
                          key={rule}
                          tone={matched ? 'normal' : 'suspicious'}
                          icon={
                            matched ? (
                              <CheckCircle2 className="h-3 w-3" />
                            ) : (
                              <AlertTriangle className="h-3 w-3" />
                            )
                          }
                          label={RULE_LABELS[rule] ?? rule}
                        />
                      );
                    })}
                  </div>
                </div>

                <div className="rounded-base border border-border bg-background p-3.5">
                  <p className="mb-2 text-xs font-semibold uppercase tracking-wide text-text-muted">
                    Triggered rules
                  </p>
                  {lastResult.triggeredRules.length === 0 ? (
                    <p className="text-xs text-text-muted">No rules triggered.</p>
                  ) : (
                    <div className="flex flex-wrap gap-1.5">
                      {lastResult.triggeredRules.map((rule) => (
                        <Badge
                          key={rule}
                          tone={lastResult.expectedRules.includes(rule) ? 'normal' : 'info'}
                          icon={<Zap className="h-3 w-3" />}
                          label={RULE_LABELS[rule] ?? rule}
                        />
                      ))}
                    </div>
                  )}
                </div>
              </div>

              <div className="overflow-x-auto">
                <table className="w-full border-collapse text-left text-sm">
                  <thead>
                    <tr className="border-b border-border text-xs font-semibold uppercase tracking-wide text-text-muted">
                      <th className="px-3 py-2.5">Date</th>
                      <th className="px-3 py-2.5">Merchant</th>
                      <th className="px-3 py-2.5 text-right">Amount</th>
                      <th className="px-3 py-2.5">Type</th>
                      <th className="px-3 py-2.5">Location</th>
                      <th className="px-3 py-2.5">Status</th>
                      <th className="px-3 py-2.5">Risk</th>
                      <th className="px-3 py-2.5 text-right">Score</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-border">
                    {lastResult.transactions.map((tx) => (
                      <tr key={tx.id} className="hover:bg-background">
                        <td className="px-3 py-3 text-xs text-text-muted">
                          {formatDateTime(tx.transactionTimestamp)}
                        </td>
                        <td className="px-3 py-3 font-medium text-text">{tx.merchantName}</td>
                        <td className="tabular-money px-3 py-3 text-right font-semibold text-text">
                          {formatInr(tx.amount)}
                        </td>
                        <td className="px-3 py-3 text-text">{tx.transactionType}</td>
                        <td className="px-3 py-3 text-text">{tx.location}</td>
                        <td className="px-3 py-3">
                          <StatusBadge status={tx.status} />
                        </td>
                        <td className="px-3 py-3">
                          <RiskBadge classification={tx.riskClassification} />
                        </td>
                        <td className="px-3 py-3 text-right">
                          <RiskScoreLabel score={tx.riskScore} />
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          )}
        </Card>
      </div>
    </div>
  );
}
