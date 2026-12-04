import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  AlertTriangle,
  CheckCircle2,
  RefreshCw,
  Save,
  ShieldAlert,
  Sliders,
} from 'lucide-react';
import { useMemo, useState, type FormEvent } from 'react';
import { adminRulesApi, parseApiError, queryKeys } from '../../api';
import {
  Badge,
  Button,
  Card,
  EmptyState,
  ErrorState,
  Input,
  Skeleton,
} from '../../components/ui';
import { useToast } from '../../hooks/useToast';
import type {
  ClassificationThresholdsView,
  RuleCode,
  RuleConfigView,
  RulesOverviewResponse,
} from '../../types';
import { formatDateTime } from '../../utils/format';

interface ParamMeta {
  label: string;
  unit: string;
  range: string;
  integer?: boolean;
}

const PARAM_METADATA: Record<RuleCode, Record<string, ParamMeta>> = {
  HIGH_VALUE: {
    absoluteLimit: { label: 'Absolute Limit', unit: 'INR', range: '1 – 10,000,000' },
    customerMaxFactor: { label: 'Customer Max Factor', unit: '× max', range: '1 – 100' },
    minHistoryCount: { label: 'Min History Count', unit: 'txns', range: '1 – 100', integer: true },
    historyWindowDays: { label: 'History Window', unit: 'days', range: '1 – 365', integer: true },
  },
  REPEATED_TXN: {
    repeatCount: { label: 'Repeat Count', unit: 'txns', range: '2 – 20', integer: true },
    windowSeconds: { label: 'Window', unit: 'seconds', range: '10 – 86,400', integer: true },
    amountTolerancePercent: { label: 'Amount Tolerance', unit: '%', range: '0 – 50' },
  },
  UNUSUAL_SPENDING: {
    deviationMultiplier: { label: 'Deviation Multiplier', unit: '× median', range: '1 – 100' },
    minHistoryCount: { label: 'Min History Count', unit: 'txns', range: '1 – 100', integer: true },
    baselineWindowDays: { label: 'Baseline Window', unit: 'days', range: '1 – 365', integer: true },
    baselineMaxSamples: {
      label: 'Baseline Max Samples',
      unit: 'txns',
      range: '5 – 1,000 (≥ minHistoryCount)',
      integer: true,
    },
    fallbackThreshold: { label: 'Fallback Threshold', unit: 'INR', range: '1 – 10,000,000' },
  },
  UNUSUAL_LOCATION: {
    lookbackDays: { label: 'Lookback Window', unit: 'days', range: '1 – 730', integer: true },
  },
  HIGH_FREQUENCY: {
    maxTransactions: { label: 'Max Transactions', unit: 'txns', range: '1 – 100', integer: true },
    windowSeconds: { label: 'Window', unit: 'seconds', range: '10 – 86,400', integer: true },
  },
};

interface RuleDraft {
  enabled: boolean;
  weight: string;
  params: Record<string, string>;
}

interface RuleCardState {
  draft: RuleDraft;
  fieldErrors: Record<string, string>;
  formError: string | null;
  conflictMessage: string | null;
}

interface ThresholdsDraft {
  suspiciousMin: string;
  highRiskMin: string;
}

interface ThresholdsState {
  draft: ThresholdsDraft;
  fieldErrors: Record<string, string>;
  formError: string | null;
}

interface EditsState {
  syncVersion: number;
  rules: Partial<Record<RuleCode, RuleCardState>>;
  thresholds: ThresholdsState | null;
}

function buildRuleDraft(rule: RuleConfigView): RuleDraft {
  const params: Record<string, string> = {};
  const metaKeys = Object.keys(PARAM_METADATA[rule.ruleCode] ?? {});
  const allKeys = new Set([...metaKeys, ...Object.keys(rule.params ?? {})]);
  for (const key of allKeys) {
    const val = rule.params?.[key];
    params[key] = val === undefined || val === null ? '' : String(val);
  }
  return {
    enabled: rule.enabled,
    weight: String(rule.weight),
    params,
  };
}

function buildThresholdsDraft(thresholds: ClassificationThresholdsView): ThresholdsDraft {
  return {
    suspiciousMin: String(thresholds.suspiciousMin),
    highRiskMin: String(thresholds.highRiskMin),
  };
}

function parseNumericInput(raw: string): number {
  const trimmed = raw.trim();
  if (trimmed === '') {
    return Number.NaN;
  }
  return Number(trimmed);
}

function formatParamLabel(key: string, meta?: ParamMeta): string {
  if (meta) {
    return `${meta.label} (${meta.unit})`;
  }
  return key;
}

export function RulesPage() {
  const queryClient = useQueryClient();
  const { pushToast } = useToast();

  const { data, dataUpdatedAt, isLoading, isError, error, refetch, isFetching } = useQuery({
    queryKey: queryKeys.admin.rules,
    queryFn: () => adminRulesApi.getAll(),
  });

  const [edits, setEdits] = useState<EditsState>({
    syncVersion: 0,
    rules: {},
    thresholds: null,
  });

  const activeRuleStates = useMemo(
    () => (edits.syncVersion === dataUpdatedAt ? edits.rules : {}),
    [edits.rules, edits.syncVersion, dataUpdatedAt],
  );
  const activeThresholdsState =
    edits.syncVersion === dataUpdatedAt ? edits.thresholds : null;

  const getRuleState = (rule: RuleConfigView): RuleCardState =>
    activeRuleStates[rule.ruleCode] ?? {
      draft: buildRuleDraft(rule),
      fieldErrors: {},
      formError: null,
      conflictMessage: null,
    };

  const thresholdsState: ThresholdsState = activeThresholdsState ?? {
    draft: data
      ? buildThresholdsDraft(data.classificationThresholds)
      : { suspiciousMin: '', highRiskMin: '' },
    fieldErrors: {},
    formError: null,
  };

  const updateRuleState = (
    rule: RuleConfigView,
    updater: (current: RuleCardState) => RuleCardState,
  ) => {
    setEdits((prev) => {
      const baseRules = prev.syncVersion === dataUpdatedAt ? prev.rules : {};
      const baseThresholds = prev.syncVersion === dataUpdatedAt ? prev.thresholds : null;
      const current = baseRules[rule.ruleCode] ?? {
        draft: buildRuleDraft(rule),
        fieldErrors: {},
        formError: null,
        conflictMessage: null,
      };
      return {
        syncVersion: dataUpdatedAt,
        rules: {
          ...baseRules,
          [rule.ruleCode]: updater(current),
        },
        thresholds: baseThresholds,
      };
    });
  };

  const updateThresholdsState = (updater: (current: ThresholdsState) => ThresholdsState) => {
    setEdits((prev) => {
      const baseRules = prev.syncVersion === dataUpdatedAt ? prev.rules : {};
      const baseThresholds = prev.syncVersion === dataUpdatedAt ? prev.thresholds : null;
      const current = baseThresholds ?? {
        draft: data
          ? buildThresholdsDraft(data.classificationThresholds)
          : { suspiciousMin: '', highRiskMin: '' },
        fieldErrors: {},
        formError: null,
      };
      return {
        syncVersion: dataUpdatedAt,
        rules: baseRules,
        thresholds: updater(current),
      };
    });
  };

  const updateRuleMutation = useMutation({
    mutationFn: async (input: {
      rule: RuleConfigView;
      enabled: boolean;
      weight: number;
      params: Record<string, number>;
      version: number;
    }) => {
      return adminRulesApi.updateRule(input.rule.ruleCode, {
        enabled: input.enabled,
        weight: input.weight,
        params: input.params,
        version: input.version,
      });
    },
    onSuccess: (response, variables) => {
      pushToast('success', `${response.rule.name} saved (v${response.rule.version}).`);
      queryClient.setQueryData<RulesOverviewResponse>(queryKeys.admin.rules, (prev) => {
        if (!prev) {
          return prev;
        }
        const nextRules = prev.rules.map((r) =>
          r.ruleCode === variables.rule.ruleCode ? response.rule : r,
        );
        const nextWeightSum = nextRules.reduce(
          (sum, r) => sum + (r.enabled ? r.weight : 0),
          0,
        );
        return {
          ...prev,
          rules: nextRules,
          weightSum: nextWeightSum,
          warnings: response.warnings,
        };
      });
      setEdits((prev) => {
        if (prev.syncVersion !== dataUpdatedAt) {
          return prev;
        }
        const nextRules = { ...prev.rules };
        delete nextRules[variables.rule.ruleCode];
        return { ...prev, rules: nextRules };
      });
    },
    onError: (err, variables) => {
      const apiError = parseApiError(err);
      if (apiError.status === 409 || apiError.code === 'CONFIG_VERSION_CONFLICT') {
        const message = 'Someone else changed this — reload';
        updateRuleState(variables.rule, (current) => ({
          ...current,
          fieldErrors: {},
          formError: null,
          conflictMessage: message,
        }));
        pushToast('error', message);
        return;
      }

      const fieldErrors = apiError.fieldErrors;
      const hasFieldErrors = Object.keys(fieldErrors).length > 0;
      updateRuleState(variables.rule, (current) => ({
        ...current,
        fieldErrors,
        formError: hasFieldErrors ? null : apiError.message,
        conflictMessage: null,
      }));
      pushToast('error', apiError.message);
    },
  });

  const updateThresholdsMutation = useMutation({
    mutationFn: async (input: { suspiciousMin: number; highRiskMin: number; version: number }) =>
      adminRulesApi.updateThresholds(input),
    onSuccess: (updated) => {
      pushToast('success', 'Classification thresholds updated.');
      queryClient.setQueryData<RulesOverviewResponse>(queryKeys.admin.rules, (prev) =>
        prev ? { ...prev, classificationThresholds: updated } : prev,
      );
      setEdits((prev) =>
        prev.syncVersion === dataUpdatedAt ? { ...prev, thresholds: null } : prev,
      );
    },
    onError: (err) => {
      const apiError = parseApiError(err);
      if (apiError.status === 409 || apiError.code === 'CONFIG_VERSION_CONFLICT') {
        const message = 'Someone else changed this — reload';
        updateThresholdsState((current) => ({
          ...current,
          fieldErrors: {},
          formError: message,
        }));
        pushToast('error', message);
        return;
      }
      const fieldErrors = apiError.fieldErrors;
      const hasFieldErrors = Object.keys(fieldErrors).length > 0;
      updateThresholdsState((current) => ({
        ...current,
        fieldErrors,
        formError: hasFieldErrors ? null : apiError.message,
      }));
      pushToast('error', apiError.message);
    },
  });

  const liveWeightSum = useMemo(() => {
    if (!data) {
      return 0;
    }
    return data.rules.reduce((sum, rule) => {
      const state = activeRuleStates[rule.ruleCode];
      const enabled = state ? state.draft.enabled : rule.enabled;
      if (!enabled) {
        return sum;
      }
      const rawWeight = state ? parseNumericInput(state.draft.weight) : rule.weight;
      return sum + (Number.isFinite(rawWeight) ? rawWeight : 0);
    }, 0);
  }, [data, activeRuleStates]);

  const handleToggleRule = (rule: RuleConfigView) => {
    updateRuleState(rule, (current) => ({
      ...current,
      draft: { ...current.draft, enabled: !current.draft.enabled },
      conflictMessage: null,
    }));
  };

  const handleWeightChange = (rule: RuleConfigView, value: string) => {
    updateRuleState(rule, (current) => {
      const nextErrors = { ...current.fieldErrors };
      delete nextErrors.weight;
      return {
        ...current,
        draft: { ...current.draft, weight: value },
        fieldErrors: nextErrors,
        formError: null,
      };
    });
  };

  const handleParamChange = (rule: RuleConfigView, key: string, value: string) => {
    updateRuleState(rule, (current) => {
      const nextErrors = { ...current.fieldErrors };
      delete nextErrors[`params.${key}`];
      return {
        ...current,
        draft: {
          ...current.draft,
          params: { ...current.draft.params, [key]: value },
        },
        fieldErrors: nextErrors,
        formError: null,
      };
    });
  };

  const handleSaveRule = (event: FormEvent, rule: RuleConfigView) => {
    event.preventDefault();
    const state = getRuleState(rule);

    const parsedWeight = parseNumericInput(state.draft.weight);
    const parsedParams: Record<string, number> = {};
    for (const [key, rawVal] of Object.entries(state.draft.params)) {
      const num = parseNumericInput(rawVal);
      parsedParams[key] = Number.isFinite(num) ? num : -1;
    }

    updateRuleMutation.mutate({
      rule,
      enabled: state.draft.enabled,
      weight: Number.isFinite(parsedWeight) ? parsedWeight : -1,
      params: parsedParams,
      version: rule.version,
    });
  };

  const handleSaveThresholds = (event: FormEvent) => {
    event.preventDefault();
    if (!data) {
      return;
    }
    const suspiciousMin = parseNumericInput(thresholdsState.draft.suspiciousMin);
    const highRiskMin = parseNumericInput(thresholdsState.draft.highRiskMin);
    updateThresholdsMutation.mutate({
      suspiciousMin: Number.isFinite(suspiciousMin) ? suspiciousMin : -1,
      highRiskMin: Number.isFinite(highRiskMin) ? highRiskMin : -1,
      version: data.classificationThresholds.version,
    });
  };

  const savingRuleCode = updateRuleMutation.isPending
    ? updateRuleMutation.variables?.rule.ruleCode
    : null;

  if (isLoading) {
    return (
      <div className="space-y-6">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <Skeleton className="h-8 w-64" label="Loading detection rules header" />
          <Skeleton className="h-9 w-28" label="Loading reload action" />
        </div>
        <Skeleton className="h-16 w-full" label="Loading weight summary" />
        <Skeleton className="h-44 w-full" label="Loading classification thresholds" />
        <div className="grid gap-5 lg:grid-cols-2">
          <Skeleton className="h-72 w-full" label="Loading rule card 1" />
          <Skeleton className="h-72 w-full" label="Loading rule card 2" />
        </div>
      </div>
    );
  }

  if (isError) {
    return (
      <ErrorState
        title="Unable to load detection rules"
        message={parseApiError(error).message}
        onRetry={() => void refetch()}
      />
    );
  }

  if (!data || data.rules.length === 0) {
    return (
      <EmptyState
        title="No detection rules configured"
        description="Seeded fraud rules will appear here once initialized."
        icon={<Sliders className="h-6 w-6" />}
      />
    );
  }

  const isWeightSumExact = liveWeightSum === 100;
  const suspiciousNum = parseNumericInput(thresholdsState.draft.suspiciousMin);
  const highRiskNum = parseNumericInput(thresholdsState.draft.highRiskMin);
  const hasValidBandPreview =
    Number.isFinite(suspiciousNum) &&
    Number.isFinite(highRiskNum) &&
    suspiciousNum >= 1 &&
    suspiciousNum < highRiskNum &&
    highRiskNum <= 100;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold text-text">Detection Rules</h1>
          <p className="mt-1 text-sm text-text-muted">
            Configure rule weights, parameters, and risk classification thresholds.
          </p>
        </div>
        <Button
          variant="secondary"
          size="sm"
          icon={<RefreshCw className={isFetching ? 'h-4 w-4 animate-spin' : 'h-4 w-4'} />}
          disabled={isFetching}
          onClick={() => void refetch()}
        >
          Reload
        </Button>
      </div>

      {/* Weight-sum indicator & server warnings */}
      <section
        aria-live="polite"
        className={[
          'flex flex-col gap-2 rounded-card border p-4',
          isWeightSumExact
            ? 'border-normal/30 bg-normal-soft/60 text-text'
            : 'border-suspicious/40 bg-suspicious-soft/70 text-text',
        ].join(' ')}
      >
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-2.5">
            {isWeightSumExact ? (
              <CheckCircle2 className="h-5 w-5 shrink-0 text-normal" aria-hidden="true" />
            ) : (
              <AlertTriangle className="h-5 w-5 shrink-0 text-suspicious" aria-hidden="true" />
            )}
            <div>
              <p className="text-sm font-semibold text-text">
                Enabled Weight Sum: {liveWeightSum}%
                {!isWeightSumExact && ' (recommended: 100%)'}
              </p>
              <p className="text-xs text-text-muted">
                Server persisted sum: {data.weightSum}% across enabled rules.
              </p>
            </div>
          </div>
          <Badge
            tone={isWeightSumExact ? 'normal' : liveWeightSum === 0 ? 'high-risk' : 'suspicious'}
            icon={
              isWeightSumExact ? (
                <CheckCircle2 className="h-3.5 w-3.5" />
              ) : (
                <AlertTriangle className="h-3.5 w-3.5" />
              )
            }
            label={isWeightSumExact ? 'Balanced (100%)' : `Sum ${liveWeightSum}%`}
          />
        </div>
        {data.warnings.length > 0 && (
          <ul className="list-disc space-y-0.5 pl-7 text-xs text-suspicious">
            {data.warnings.map((warning) => (
              <li key={warning}>{warning}</li>
            ))}
          </ul>
        )}
      </section>

      {/* Classification thresholds card */}
      <Card
        title="Classification Thresholds"
        description="Controls how weighted risk scores map to NORMAL, SUSPICIOUS, and HIGH_RISK."
        action={
          <Badge
            tone="info"
            icon={<ShieldAlert className="h-3.5 w-3.5" />}
            label="Score 0 – 100"
          />
        }
        footer={
          <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-text-muted">
            <span>
              Last updated by{' '}
              <strong className="text-text">
                {data.classificationThresholds.updatedBy ?? 'System'}
              </strong>{' '}
              · {formatDateTime(data.classificationThresholds.updatedAt)}
            </span>
            <span className="font-mono">v{data.classificationThresholds.version}</span>
          </div>
        }
      >
        <form onSubmit={handleSaveThresholds} className="space-y-4">
          {thresholdsState.formError && (
            <div
              role="alert"
              className="rounded-base border border-high-risk/40 bg-high-risk-soft px-3 py-2 text-xs font-medium text-high-risk"
            >
              {thresholdsState.formError}
            </div>
          )}

          <div className="grid gap-4 sm:grid-cols-2">
            <Input
              label="Suspicious Minimum (points)"
              type="number"
              step="1"
              value={thresholdsState.draft.suspiciousMin}
              onChange={(e) => {
                updateThresholdsState((prev) => {
                  const nextErrors = { ...prev.fieldErrors };
                  delete nextErrors.suspiciousMin;
                  return {
                    draft: { ...prev.draft, suspiciousMin: e.target.value },
                    fieldErrors: nextErrors,
                    formError: null,
                  };
                });
              }}
              error={thresholdsState.fieldErrors.suspiciousMin}
              helperText="Allowed: 1 – 100, strictly less than High-Risk Minimum"
            />
            <Input
              label="High-Risk Minimum (points)"
              type="number"
              step="1"
              value={thresholdsState.draft.highRiskMin}
              onChange={(e) => {
                updateThresholdsState((prev) => {
                  const nextErrors = { ...prev.fieldErrors };
                  delete nextErrors.highRiskMin;
                  return {
                    draft: { ...prev.draft, highRiskMin: e.target.value },
                    fieldErrors: nextErrors,
                    formError: null,
                  };
                });
              }}
              error={thresholdsState.fieldErrors.highRiskMin}
              helperText="Allowed: 1 – 100, strictly greater than Suspicious Minimum"
            />
          </div>

          <div className="flex flex-wrap items-center justify-between gap-3 pt-1">
            <div className="text-xs text-text-muted">
              {hasValidBandPreview ? (
                <span>
                  Normal: 0–{suspiciousNum - 1} · Suspicious: {suspiciousNum}–{highRiskNum - 1} ·
                  High-Risk: {highRiskNum}–100
                </span>
              ) : (
                <span>Enter valid ascending thresholds (1 ≤ suspiciousMin &lt; highRiskMin ≤ 100).</span>
              )}
            </div>
            <Button
              type="submit"
              size="sm"
              loading={updateThresholdsMutation.isPending}
              icon={<Save className="h-4 w-4" />}
            >
              Save Thresholds
            </Button>
          </div>
        </form>
      </Card>

      {/* Per-rule configuration cards */}
      <div className="grid gap-5 lg:grid-cols-2">
        {data.rules.map((rule) => {
          const state = getRuleState(rule);
          const metaMap = PARAM_METADATA[rule.ruleCode] ?? {};
          const paramKeys = Object.keys(state.draft.params);
          const isSavingThisRule = savingRuleCode === rule.ruleCode;

          return (
            <Card
              key={rule.ruleCode}
              title={rule.name}
              description={rule.description}
              action={
                <div className="flex items-center gap-2.5">
                  <Badge
                    tone={state.draft.enabled ? 'normal' : 'neutral'}
                    icon={
                      <span
                        className={[
                          'h-2 w-2 rounded-full',
                          state.draft.enabled ? 'bg-normal' : 'bg-text-muted',
                        ].join(' ')}
                      />
                    }
                    label={state.draft.enabled ? 'Enabled' : 'Disabled'}
                  />
                  <button
                    type="button"
                    role="switch"
                    aria-checked={state.draft.enabled}
                    aria-label={`Toggle ${rule.name}`}
                    onClick={() => handleToggleRule(rule)}
                    className={[
                      'relative inline-flex h-6 w-11 shrink-0 cursor-pointer items-center rounded-full border transition-colors duration-150',
                      state.draft.enabled
                        ? 'border-primary bg-primary'
                        : 'border-border bg-background',
                    ].join(' ')}
                  >
                    <span
                      className={[
                        'inline-block h-4 w-4 transform rounded-full bg-surface shadow-sm transition-transform duration-150',
                        state.draft.enabled ? 'translate-x-6' : 'translate-x-1',
                      ].join(' ')}
                    />
                  </button>
                </div>
              }
              footer={
                <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-text-muted">
                  <span>
                    Updated by <strong className="text-text">{rule.updatedBy ?? 'System'}</strong> ·{' '}
                    {formatDateTime(rule.updatedAt)}
                  </span>
                  <span className="font-mono">v{rule.version}</span>
                </div>
              }
            >
              <form onSubmit={(e) => handleSaveRule(e, rule)} className="space-y-4">
                {state.conflictMessage && (
                  <div
                    role="alert"
                    className="flex flex-wrap items-center justify-between gap-2 rounded-base border border-high-risk/40 bg-high-risk-soft px-3 py-2 text-xs text-high-risk"
                  >
                    <span className="font-medium">{state.conflictMessage}</span>
                    <Button
                      type="button"
                      variant="secondary"
                      size="sm"
                      onClick={() => void refetch()}
                    >
                      Reload
                    </Button>
                  </div>
                )}

                {state.formError && (
                  <div
                    role="alert"
                    className="rounded-base border border-high-risk/40 bg-high-risk-soft px-3 py-2 text-xs font-medium text-high-risk"
                  >
                    {state.formError}
                  </div>
                )}

                <Input
                  label="Weight (%)"
                  type="number"
                  step="1"
                  value={state.draft.weight}
                  onChange={(e) => handleWeightChange(rule, e.target.value)}
                  error={state.fieldErrors.weight}
                  helperText="Allowed: 0 – 100 (integer)"
                />

                {paramKeys.length > 0 && (
                  <div className="grid gap-3 sm:grid-cols-2">
                    {paramKeys.map((key) => {
                      const meta = metaMap[key];
                      return (
                        <Input
                          key={key}
                          label={formatParamLabel(key, meta)}
                          type="number"
                          step={meta?.integer ? '1' : 'any'}
                          value={state.draft.params[key] ?? ''}
                          onChange={(e) => handleParamChange(rule, key, e.target.value)}
                          error={state.fieldErrors[`params.${key}`]}
                          helperText={meta ? `Allowed: ${meta.range}` : undefined}
                        />
                      );
                    })}
                  </div>
                )}

                <div className="flex items-center justify-between gap-2 pt-1">
                  <span className="font-mono text-xs text-text-muted">{rule.ruleCode}</span>
                  <Button
                    type="submit"
                    size="sm"
                    loading={isSavingThisRule}
                    icon={<Save className="h-4 w-4" />}
                  >
                    Save
                  </Button>
                </div>
              </form>
            </Card>
          );
        })}
      </div>
    </div>
  );
}
