import { useQuery } from '@tanstack/react-query';
import { Bell, ChevronRight, ShieldCheck } from 'lucide-react';
import { useState } from 'react';
import { customerApi, parseApiError, queryKeys } from '../../api';
import {
  Card,
  Drawer,
  EmptyState,
  ErrorState,
  InvestigationStatusBadge,
  Pagination,
  RiskBadge,
  RiskScoreLabel,
  Select,
  SeverityBadge,
  Skeleton,
  StatusBadge,
} from '../../components/ui';
import type { InvestigationStatus } from '../../types';
import { formatDateTime, formatInr } from '../../utils/format';

const STATUS_OPTIONS = [
  { value: '', label: 'All statuses' },
  { value: 'UNDER_INVESTIGATION', label: 'Under investigation' },
  { value: 'CONFIRMED_FRAUD', label: 'Confirmed fraud' },
  { value: 'FALSE_POSITIVE', label: 'False positive' },
] as const;

const PAGE_SIZE = 10;

export function AlertsPage() {
  const [statusFilter, setStatusFilter] = useState<InvestigationStatus | ''>('');
  const [page, setPage] = useState(0);
  const [selectedAlertId, setSelectedAlertId] = useState<string | null>(null);

  const filters = {
    investigationStatus: statusFilter || undefined,
    page,
    size: PAGE_SIZE,
  };

  const { data, isLoading, isError, error, refetch } = useQuery({
    queryKey: queryKeys.customer.alerts(filters),
    queryFn: () => customerApi.listAlerts(filters),
  });

  const detailQuery = useQuery({
    queryKey: queryKeys.customer.alertDetail(selectedAlertId ?? ''),
    queryFn: () => customerApi.getAlert(selectedAlertId!),
    enabled: Boolean(selectedAlertId),
  });

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="text-xl font-semibold text-text">My Alerts</h1>
          <p className="mt-1 text-sm text-text-muted">
            Review security alerts raised on your flagged or blocked transactions.
          </p>
        </div>

        <div className="w-full sm:w-56">
          <Select
            label="Investigation Status"
            value={statusFilter}
            options={STATUS_OPTIONS.map((o) => ({ value: o.value, label: o.label }))}
            onChange={(e) => {
              setStatusFilter(e.target.value as InvestigationStatus | '');
              setPage(0);
            }}
          />
        </div>
      </div>

      {isLoading ? (
        <div className="grid gap-4 md:grid-cols-2">
          <Skeleton className="h-44 w-full" label="Loading alert 1" />
          <Skeleton className="h-44 w-full" label="Loading alert 2" />
          <Skeleton className="h-44 w-full" label="Loading alert 3" />
          <Skeleton className="h-44 w-full" label="Loading alert 4" />
        </div>
      ) : isError ? (
        <ErrorState
          title="Unable to load your alerts"
          message={parseApiError(error).message}
          onRetry={() => void refetch()}
        />
      ) : !data || data.content.length === 0 ? (
        <EmptyState
          title="No alerts found"
          description={
            statusFilter
              ? 'No alerts match the selected investigation status.'
              : 'You have no flagged or blocked transaction alerts.'
          }
          icon={<Bell className="h-6 w-6" />}
        />
      ) : (
        <>
          <div className="grid gap-4 md:grid-cols-2">
            {data.content.map((alert) => (
              <button
                key={alert.id}
                type="button"
                onClick={() => setSelectedAlertId(alert.id)}
                className="group text-left focus:outline-none"
              >
                <Card className="h-full transition-colors duration-150 group-hover:border-primary/50 group-focus-visible:ring-2 group-focus-visible:ring-primary">
                  <div className="flex flex-col gap-3">
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <div className="flex flex-wrap items-center gap-2">
                        <SeverityBadge severity={alert.severity} />
                        <RiskBadge classification={alert.riskClassification} />
                      </div>
                      <InvestigationStatusBadge status={alert.investigationStatus} />
                    </div>

                    <div className="flex items-baseline justify-between gap-3">
                      <div>
                        <p className="text-sm font-semibold text-text">
                          {alert.transaction?.merchantName ?? 'Transaction'}
                        </p>
                        <p className="text-xs text-text-muted">
                          {alert.transaction
                            ? formatDateTime(alert.transaction.transactionTimestamp)
                            : formatDateTime(alert.createdAt)}
                        </p>
                      </div>
                      <div className="text-right">
                        <p className="text-base font-semibold text-text">
                          {alert.transaction ? formatInr(alert.transaction.amount) : '—'}
                        </p>
                        {alert.transaction && (
                          <div className="mt-1 flex justify-end">
                            <StatusBadge status={alert.transaction.status} />
                          </div>
                        )}
                      </div>
                    </div>

                    <div className="flex items-center justify-between border-t border-border pt-3 text-xs text-text-muted">
                      <RiskScoreLabel score={alert.riskScore} />
                      <span className="inline-flex items-center gap-1 font-medium text-primary">
                        View details
                        <ChevronRight className="h-3.5 w-3.5" aria-hidden="true" />
                      </span>
                    </div>
                  </div>
                </Card>
              </button>
            ))}
          </div>

          <Pagination
            page={data.page}
            totalPages={data.totalPages}
            totalElements={data.totalElements}
            size={data.size}
            onPageChange={setPage}
          />
        </>
      )}

      <Drawer
        isOpen={Boolean(selectedAlertId)}
        onClose={() => setSelectedAlertId(null)}
        title="Alert Details"
      >
        {detailQuery.isLoading ? (
          <div className="space-y-4">
            <Skeleton className="h-16 w-full" label="Loading alert summary" />
            <Skeleton className="h-28 w-full" label="Loading transaction details" />
            <Skeleton className="h-40 w-full" label="Loading risk explanation" />
          </div>
        ) : detailQuery.isError ? (
          <ErrorState
            title="Unable to load alert details"
            message={parseApiError(detailQuery.error).message}
            onRetry={() => void detailQuery.refetch()}
          />
        ) : detailQuery.data ? (
          <div className="space-y-5">
            <div className="flex flex-wrap items-center justify-between gap-2 rounded-card border border-border bg-background p-4">
              <div className="flex flex-wrap items-center gap-2">
                <SeverityBadge severity={detailQuery.data.severity} />
                <RiskBadge classification={detailQuery.data.riskClassification} />
              </div>
              <InvestigationStatusBadge status={detailQuery.data.investigationStatus} />
            </div>

            <section className="space-y-2 rounded-card border border-border p-4">
              <h3 className="text-sm font-semibold text-text">Transaction Summary</h3>
              <dl className="grid grid-cols-2 gap-3 text-sm">
                <div>
                  <dt className="text-xs text-text-muted">Merchant</dt>
                  <dd className="font-medium text-text">
                    {detailQuery.data.transaction?.merchantName ?? '—'}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs text-text-muted">Amount</dt>
                  <dd className="font-medium text-text">
                    {detailQuery.data.transaction
                      ? formatInr(detailQuery.data.transaction.amount)
                      : '—'}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs text-text-muted">Timestamp</dt>
                  <dd className="text-text">
                    {detailQuery.data.transaction
                      ? formatDateTime(detailQuery.data.transaction.transactionTimestamp)
                      : formatDateTime(detailQuery.data.createdAt)}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs text-text-muted">Transaction Status</dt>
                  <dd className="mt-0.5">
                    {detailQuery.data.transaction ? (
                      <StatusBadge status={detailQuery.data.transaction.status} />
                    ) : (
                      '—'
                    )}
                  </dd>
                </div>
              </dl>
            </section>

            <section className="space-y-3 rounded-card border border-border p-4">
              <div className="flex items-center justify-between gap-2">
                <h3 className="text-sm font-semibold text-text">Why this was flagged</h3>
                <RiskScoreLabel score={detailQuery.data.riskScore} />
              </div>

              {detailQuery.data.riskAssessment?.triggeredRules.length ? (
                <ul className="space-y-2">
                  {detailQuery.data.riskAssessment.triggeredRules.map((rule) => (
                    <li
                      key={rule.ruleCode}
                      className="rounded-base border border-border bg-background p-3"
                    >
                      <p className="text-xs font-semibold text-text">{rule.ruleName}</p>
                      <p className="mt-0.5 text-xs text-text-muted">{rule.customerSummary}</p>
                    </li>
                  ))}
                </ul>
              ) : (
                <div className="flex items-center gap-2 text-xs text-text-muted">
                  <ShieldCheck className="h-4 w-4 text-normal" aria-hidden="true" />
                  <span>No specific rule explanations available.</span>
                </div>
              )}

              {detailQuery.data.riskAssessment?.assessedAt && (
                <p className="text-xs text-text-muted">
                  Assessed at {formatDateTime(detailQuery.data.riskAssessment.assessedAt)}
                </p>
              )}
            </section>
          </div>
        ) : null}
      </Drawer>
    </div>
  );
}
