import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, PlayCircle, Square } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { parseApiError, queryKeys, simulatorApi } from '../../../api';
import { Button, Card, ErrorState, Input, Skeleton } from '../../../components/ui';
import { useToast } from '../../../hooks/useToast';
import type { AutoSimulationStatusResponse, SimulatorLimitsResponse } from '../../../types';
import { formatDateTime } from '../../../utils/format';

const POLL_INTERVAL_MS = 2000;

const CONFLICT_MESSAGES: Record<string, string> = {
  SIMULATION_ALREADY_RUNNING: 'An automatic simulation is already running for your account.',
  SIMULATION_CAPACITY_REACHED:
    'The system is running the maximum number of simulations right now. Please try again shortly.',
  SIMULATION_CAP_REACHED:
    'You have reached your simulated transaction limit, or this run would exceed it.',
};

/** Maps an API error to a readable message, translating 409 conflict codes. */
function toSimulationErrorMessage(error: unknown): string {
  const apiError = parseApiError(error);
  return CONFLICT_MESSAGES[apiError.code] ?? apiError.problem.detail ?? apiError.message;
}

function clamp(value: number, min: number, max: number): number {
  return Math.min(max, Math.max(min, value));
}

const STATE_LABEL: Record<AutoSimulationStatusResponse['state'], string> = {
  IDLE: 'Idle',
  RUNNING: 'Running',
  COMPLETED: 'Completed',
  STOPPED: 'Stopped',
};

export function AutoSimulationPanel() {
  const limitsQuery = useQuery({
    queryKey: queryKeys.simulator.limits,
    queryFn: simulatorApi.getLimits,
  });

  if (limitsQuery.isLoading) {
    return (
      <Card title="Automatic Simulation">
        <Skeleton className="h-32 w-full" label="Loading simulation limits" />
      </Card>
    );
  }
  if (limitsQuery.isError || !limitsQuery.data) {
    return (
      <ErrorState
        title="Could not load simulation limits"
        message={parseApiError(limitsQuery.error).problem.detail}
        onRetry={() => {
          void limitsQuery.refetch();
        }}
      />
    );
  }
  return <AutoSimulationForm limits={limitsQuery.data} />;
}

function AutoSimulationForm({ limits }: { readonly limits: SimulatorLimitsResponse }) {
  const queryClient = useQueryClient();
  const { pushToast } = useToast();
  const [count, setCount] = useState<string>(String(limits.defaultCount));
  const [interval, setIntervalValue] = useState<string>(String(limits.defaultIntervalSeconds));
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [formError, setFormError] = useState<string | null>(null);

  const statusQuery = useQuery({
    queryKey: queryKeys.simulator.autoStatus,
    queryFn: simulatorApi.getAutoSimulationStatus,
    // Poll every 2 s only while RUNNING; polling stops automatically once finished.
    refetchInterval: (query) => (query.state.data?.state === 'RUNNING' ? POLL_INTERVAL_MS : false),
  });

  const refreshDependents = () => {
    void queryClient.invalidateQueries({ queryKey: queryKeys.simulator.limits });
    void queryClient.invalidateQueries({ queryKey: queryKeys.customer.overview });
    void queryClient.invalidateQueries({ queryKey: ['customer', 'transactions'] });
  };

  const startMutation = useMutation({
    mutationFn: simulatorApi.startAutoSimulation,
    onSuccess: (status) => {
      setFormError(null);
      queryClient.setQueryData(queryKeys.simulator.autoStatus, status);
      pushToast('success', `Automatic simulation started (${status.requested} transactions).`);
    },
    onError: (error: unknown) => {
      const apiError = parseApiError(error);
      if (Object.keys(apiError.fieldErrors).length > 0) {
        setFieldErrors(apiError.fieldErrors);
      }
      const message = toSimulationErrorMessage(error);
      setFormError(message);
      pushToast('error', message);
    },
  });

  const stopMutation = useMutation({
    mutationFn: simulatorApi.stopAutoSimulation,
    onSuccess: (status) => {
      queryClient.setQueryData(queryKeys.simulator.autoStatus, status);
      refreshDependents();
      pushToast('info', 'Automatic simulation stopped.');
    },
    onError: (error: unknown) => {
      const message = toSimulationErrorMessage(error);
      setFormError(message);
      pushToast('error', message);
    },
  });

  const status = statusQuery.data;
  const isRunning = status?.state === 'RUNNING';
  const remaining = Math.max(0, limits.simulatedCap - limits.simulatedUsed);
  const maxCount = Math.max(1, Math.min(limits.maxAutoCount, remaining || limits.maxAutoCount));

  const validate = (): Record<string, string> => {
    const errors: Record<string, string> = {};
    const c = Number(count);
    const i = Number(interval);
    if (!Number.isInteger(c) || c < 1 || c > limits.maxAutoCount) {
      errors.count = `Count must be a whole number from 1 to ${limits.maxAutoCount}.`;
    } else if (c > remaining) {
      errors.count = `Only ${remaining} simulated transactions remain under your cap.`;
    }
    if (!Number.isInteger(i) || i < limits.minIntervalSeconds || i > limits.maxIntervalSeconds) {
      errors.intervalSeconds = `Interval must be from ${limits.minIntervalSeconds} to ${limits.maxIntervalSeconds} seconds.`;
    }
    return errors;
  };

  const handleSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setFormError(null);
    const errors = validate();
    setFieldErrors(errors);
    if (Object.keys(errors).length > 0) {
      return;
    }
    startMutation.mutate({ count: Number(count), intervalSeconds: Number(interval) });
  };

  const progress = status && status.requested > 0 ? (status.generated / status.requested) * 100 : 0;

  return (
    <div className="grid gap-6 lg:grid-cols-12">
      <div className="lg:col-span-7">
        <Card
          title="Automatic Simulation"
          description="Generate a bounded batch of synthetic transactions at a fixed interval."
        >
          {formError && (
            <div
              role="alert"
              className="mb-4 flex items-start gap-2 rounded-base border border-high-risk/40 bg-high-risk-soft px-3 py-2.5 text-sm text-high-risk"
            >
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
              <span>{formError}</span>
            </div>
          )}
          <form onSubmit={handleSubmit} noValidate className="space-y-4">
            <div className="grid gap-4 sm:grid-cols-2">
              <Input
                label="Number of transactions"
                name="count"
                type="number"
                inputMode="numeric"
                step="1"
                min={1}
                max={maxCount}
                required
                value={count}
                helperText={`1 to ${limits.maxAutoCount} (remaining cap: ${remaining}).`}
                onChange={(e) => {
                  const raw = e.target.value;
                  setCount(raw === '' ? '' : String(clamp(Math.trunc(Number(raw)), 1, maxCount)));
                }}
                error={fieldErrors.count || undefined}
                disabled={isRunning || startMutation.isPending}
              />
              <Input
                label="Interval (seconds)"
                name="intervalSeconds"
                type="number"
                inputMode="numeric"
                step="1"
                min={limits.minIntervalSeconds}
                max={limits.maxIntervalSeconds}
                required
                value={interval}
                helperText={`${limits.minIntervalSeconds} to ${limits.maxIntervalSeconds} seconds.`}
                onChange={(e) => {
                  const raw = e.target.value;
                  setIntervalValue(
                    raw === ''
                      ? ''
                      : String(
                          clamp(
                            Math.trunc(Number(raw)),
                            limits.minIntervalSeconds,
                            limits.maxIntervalSeconds,
                          ),
                        ),
                  );
                }}
                error={fieldErrors.intervalSeconds || undefined}
                disabled={isRunning || startMutation.isPending}
              />
            </div>
            <div className="flex flex-wrap items-center gap-3 pt-2">
              <Button
                type="submit"
                loading={startMutation.isPending}
                disabled={isRunning || remaining === 0}
                icon={<PlayCircle className="h-4 w-4" />}
              >
                Start simulation
              </Button>
              <Button
                type="button"
                variant="secondary"
                loading={stopMutation.isPending}
                disabled={!isRunning}
                onClick={() => stopMutation.mutate()}
                icon={<Square className="h-4 w-4" />}
              >
                Stop
              </Button>
            </div>
          </form>
        </Card>
      </div>

      <div className="lg:col-span-5" aria-live="polite">
        <Card title="Run status" description="Updates every 2 seconds while a run is active.">
          {statusQuery.isLoading ? (
            <Skeleton className="h-24 w-full" label="Loading simulation status" />
          ) : !status ? (
            <p className="text-sm text-text-muted">No status available.</p>
          ) : (
            <div className="space-y-4">
              <p className="text-sm">
                State: <span className="font-semibold text-text">{STATE_LABEL[status.state]}</span>
              </p>
              {status.state !== 'IDLE' && (
                <>
                  <div>
                    <div className="mb-1 flex justify-between text-xs text-text-muted">
                      <span>
                        {status.generated} / {status.requested} generated
                      </span>
                      <span>every {status.intervalSeconds}s</span>
                    </div>
                    <div
                      role="progressbar"
                      aria-valuemin={0}
                      aria-valuemax={status.requested}
                      aria-valuenow={status.generated}
                      className="h-2 w-full overflow-hidden rounded-full bg-background"
                    >
                      <div className="h-full bg-primary" style={{ width: `${progress}%` }} />
                    </div>
                  </div>
                  <dl className="grid grid-cols-2 gap-3 text-sm">
                    <div>
                      <dt className="text-xs text-text-muted">Started</dt>
                      <dd>{status.startedAt ? formatDateTime(status.startedAt) : '—'}</dd>
                    </div>
                    <div>
                      <dt className="text-xs text-text-muted">Finished</dt>
                      <dd>{status.finishedAt ? formatDateTime(status.finishedAt) : '—'}</dd>
                    </div>
                  </dl>
                  {status.lastError && (
                    <p role="alert" className="text-sm text-high-risk">
                      {status.lastError}
                    </p>
                  )}
                </>
              )}
            </div>
          )}
        </Card>
      </div>
    </div>
  );
}
