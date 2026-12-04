import { useQuery } from '@tanstack/react-query';
import { ChevronDown, ChevronRight, ExternalLink } from 'lucide-react';
import { useState } from 'react';
import { Link } from 'react-router-dom';
import { adminTransactionsApi, parseApiError, queryKeys } from '../../api';
import {
  Badge,
  Drawer,
  ErrorState,
  RiskBadge,
  RiskScoreLabel,
  Skeleton,
  StatusBadge,
} from '../../components/ui';
import { formatDateTime, formatInr } from '../../utils/format';

export interface TransactionDetailDrawerProps {
  transactionId: string | null;
  onClose: () => void;
}

export function TransactionDetailDrawer({ transactionId, onClose }: TransactionDetailDrawerProps) {
  const [showSnapshot, setShowSnapshot] = useState(false);

  const { data, isLoading, isError, error, refetch } = useQuery({
    queryKey: queryKeys.admin.transactionDetail(transactionId ?? ''),
    queryFn: () => adminTransactionsApi.getById(transactionId ?? ''),
    enabled: Boolean(transactionId),
  });

  return (
    <Drawer
      isOpen={Boolean(transactionId)}
      onClose={() => {
        setShowSnapshot(false);
        onClose();
      }}
      title="Transaction Risk Details"
    >
      {isLoading ? (
        <div className="space-y-4">
          <Skeleton className="h-16 w-full" label="Loading transaction details" />
          <Skeleton className="h-28 w-full" />
          <Skeleton className="h-40 w-full" />
        </div>
      ) : isError ? (
        <ErrorState
          title="Unable to load transaction details"
          message={parseApiError(error).message}
          onRetry={() => void refetch()}
        />
      ) : data ? (
        <div className="space-y-5">
          <section className="rounded-base border border-border bg-background p-4">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <RiskScoreLabel score={data.riskAssessment.riskScore} />
              <div className="flex items-center gap-2">
                <RiskBadge classification={data.riskAssessment.classification} />
                <StatusBadge status={data.status} />
              </div>
            </div>
            <p className="mt-2 text-xs text-text-muted">
              Raw score:{' '}
              <span className="tabular-money font-semibold text-text">
                {data.riskAssessment.rawScore}
              </span>{' '}
              · Assessed {formatDateTime(data.riskAssessment.assessedAt)}
            </p>
            <p className="mt-2 text-sm text-text">{data.riskAssessment.explanation}</p>
            {data.alertId && (
              <div className="mt-3">
                <Link
                  to={`/admin/alerts/${data.alertId}`}
                  className="inline-flex items-center gap-1.5 text-xs font-medium text-primary hover:underline"
                >
                  Open linked fraud alert
                  <ExternalLink className="h-3.5 w-3.5" aria-hidden="true" />
                </Link>
              </div>
            )}
          </section>

          <section>
            <h3 className="mb-2 text-xs font-semibold uppercase tracking-wide text-text-muted">
              Transaction metadata
            </h3>
            <dl className="grid grid-cols-2 gap-3 rounded-base border border-border bg-surface p-3 text-sm">
              <div>
                <dt className="text-xs text-text-muted">Customer</dt>
                <dd className="font-medium text-text">{data.customerName ?? data.customerId}</dd>
              </div>
              <div>
                <dt className="text-xs text-text-muted">Amount</dt>
                <dd className="tabular-money font-semibold text-text">{formatInr(data.amount)}</dd>
              </div>
              <div>
                <dt className="text-xs text-text-muted">Merchant</dt>
                <dd className="font-medium text-text">{data.merchantName}</dd>
              </div>
              <div>
                <dt className="text-xs text-text-muted">Type &amp; Location</dt>
                <dd className="text-text">
                  {data.transactionType} · {data.location}
                </dd>
              </div>
              <div>
                <dt className="text-xs text-text-muted">Timestamp</dt>
                <dd className="text-text">{formatDateTime(data.transactionTimestamp)}</dd>
              </div>
              <div>
                <dt className="text-xs text-text-muted">Source</dt>
                <dd className="text-text">{data.source}</dd>
              </div>
            </dl>
          </section>

          <section>
            <h3 className="mb-2 text-xs font-semibold uppercase tracking-wide text-text-muted">
              Triggered rules ({data.riskAssessment.triggeredRules.length})
            </h3>
            {data.riskAssessment.triggeredRules.length === 0 ? (
              <p className="rounded-base border border-border bg-background px-3 py-2 text-sm text-text-muted">
                No fraud rules triggered for this transaction.
              </p>
            ) : (
              <ul className="space-y-3">
                {data.riskAssessment.triggeredRules.map((rule) => (
                  <li
                    key={rule.ruleCode}
                    className="rounded-base border border-border bg-surface p-3"
                  >
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <span className="text-sm font-semibold text-text">
                        {rule.ruleName}{' '}
                        <span className="text-xs font-normal text-text-muted">
                          ({rule.ruleCode})
                        </span>
                      </span>
                      <Badge
                        tone="suspicious"
                        icon={<span className="text-xs font-bold">+</span>}
                        label={`+${rule.contribution} (weight ${rule.weight})`}
                      />
                    </div>
                    <p className="mt-1.5 text-sm text-text">{rule.reason}</p>
                    <p className="mt-1 text-xs text-text-muted">
                      Customer summary: {rule.customerSummary}
                    </p>
                    {Object.keys(rule.evidence).length > 0 && (
                      <pre className="mt-2 overflow-x-auto rounded-base border border-border bg-background p-2 text-xs text-text">
                        {JSON.stringify(rule.evidence, null, 2)}
                      </pre>
                    )}
                  </li>
                ))}
              </ul>
            )}
          </section>

          <section className="rounded-base border border-border bg-surface">
            <button
              type="button"
              aria-expanded={showSnapshot}
              onClick={() => setShowSnapshot((prev) => !prev)}
              className="flex w-full items-center justify-between px-4 py-3 text-left text-sm font-medium text-text hover:bg-background"
            >
              <span>Configuration snapshot</span>
              {showSnapshot ? (
                <ChevronDown className="h-4 w-4 text-text-muted" aria-hidden="true" />
              ) : (
                <ChevronRight className="h-4 w-4 text-text-muted" aria-hidden="true" />
              )}
            </button>
            {showSnapshot && (
              <div className="border-t border-border p-3">
                <p className="mb-2 text-xs text-text-muted">
                  Thresholds: Suspicious ≥{' '}
                  {data.riskAssessment.configSnapshot.thresholds.suspiciousMin}, High-risk ≥{' '}
                  {data.riskAssessment.configSnapshot.thresholds.highRiskMin}
                </p>
                <pre className="overflow-x-auto rounded-base border border-border bg-background p-2 text-xs text-text">
                  {JSON.stringify(data.riskAssessment.configSnapshot.rules, null, 2)}
                </pre>
              </div>
            )}
          </section>
        </div>
      ) : null}
    </Drawer>
  );
}
