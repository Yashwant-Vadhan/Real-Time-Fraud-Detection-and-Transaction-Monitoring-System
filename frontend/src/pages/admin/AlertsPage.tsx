import { useQuery } from '@tanstack/react-query';
import { ArrowRight, RotateCcw, Search } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { adminAlertsApi, parseApiError, queryKeys } from '../../api';
import {
  Button,
  Card,
  EmptyState,
  ErrorState,
  Input,
  InvestigationStatusBadge,
  Pagination,
  RiskBadge,
  RiskScoreLabel,
  Select,
  SeverityBadge,
  Skeleton,
} from '../../components/ui';
import type { AdminAlertFilters, InvestigationStatus, RiskClassification } from '../../types';
import { formatDateTime, toIsoInstant } from '../../utils/format';

const STATUS_OPTIONS = [
  { value: 'UNDER_INVESTIGATION', label: 'Open (under investigation)' },
  { value: 'CONFIRMED_FRAUD', label: 'Confirmed Fraud' },
  { value: 'FALSE_POSITIVE', label: 'False Positive' },
] as const;

const CLASSIFICATION_OPTIONS = [
  { value: 'SUSPICIOUS', label: 'Suspicious' },
  { value: 'HIGH_RISK', label: 'High-risk' },
] as const;

const PAGE_SIZE = 20;

interface FilterDraft {
  investigationStatus: string;
  riskClassification: string;
  from: string;
  to: string;
}

const EMPTY_DRAFT: FilterDraft = {
  investigationStatus: '',
  riskClassification: '',
  from: '',
  to: '',
};

function toQueryFilters(draft: FilterDraft, page: number): AdminAlertFilters {
  return {
    investigationStatus: (draft.investigationStatus || undefined) as
      InvestigationStatus | undefined,
    riskClassification: (draft.riskClassification || undefined) as RiskClassification | undefined,
    from: toIsoInstant(draft.from, false),
    to: toIsoInstant(draft.to, true),
    page,
    size: PAGE_SIZE,
    sort: 'createdAt,desc',
  };
}

export function AlertsPage() {
  const navigate = useNavigate();
  const [draft, setDraft] = useState<FilterDraft>(EMPTY_DRAFT);
  const [applied, setApplied] = useState<FilterDraft>(EMPTY_DRAFT);
  const [page, setPage] = useState(0);

  const queryFilters = toQueryFilters(applied, page);

  const { data, isLoading, isError, error, refetch, isFetching } = useQuery({
    queryKey: queryKeys.admin.alerts(queryFilters),
    queryFn: () => adminAlertsApi.listAlerts(queryFilters),
  });

  const handleApply = (event: FormEvent) => {
    event.preventDefault();
    setPage(0);
    setApplied(draft);
  };

  const handleReset = () => {
    setDraft(EMPTY_DRAFT);
    setApplied(EMPTY_DRAFT);
    setPage(0);
  };

  const hasActiveFilters = Boolean(
    applied.investigationStatus || applied.riskClassification || applied.from || applied.to,
  );

  return (
    <div className="space-y-6">
      <header>
        <h1 className="text-xl font-semibold text-text">Fraud Alerts</h1>
        <p className="mt-1 text-sm text-text-muted">
          Review and investigate flagged and blocked transactions, sorted newest first.
        </p>
      </header>

      <Card title="Filters">
        <form onSubmit={handleApply} className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <Select
            label="Investigation status"
            placeholder="All statuses"
            options={STATUS_OPTIONS}
            value={draft.investigationStatus}
            onChange={(e) => setDraft((prev) => ({ ...prev, investigationStatus: e.target.value }))}
          />
          <Select
            label="Risk classification"
            placeholder="All classifications"
            options={CLASSIFICATION_OPTIONS}
            value={draft.riskClassification}
            onChange={(e) => setDraft((prev) => ({ ...prev, riskClassification: e.target.value }))}
          />
          <Input
            label="From date"
            type="date"
            value={draft.from}
            onChange={(e) => setDraft((prev) => ({ ...prev, from: e.target.value }))}
          />
          <Input
            label="To date"
            type="date"
            value={draft.to}
            onChange={(e) => setDraft((prev) => ({ ...prev, to: e.target.value }))}
          />
          <div className="flex flex-wrap items-center gap-2 sm:col-span-2 lg:col-span-4">
            <Button
              type="submit"
              variant="primary"
              size="sm"
              loading={isFetching}
              icon={<Search className="h-3.5 w-3.5" />}
            >
              Apply filters
            </Button>
            <Button
              type="button"
              variant="secondary"
              size="sm"
              onClick={handleReset}
              icon={<RotateCcw className="h-3.5 w-3.5" />}
            >
              Reset
            </Button>
          </div>
        </form>
      </Card>

      <Card title="Alerts queue">
        {isLoading ? (
          <div className="space-y-3">
            <Skeleton className="h-10 w-full" label="Loading fraud alerts" />
            <Skeleton className="h-10 w-full" />
            <Skeleton className="h-10 w-full" />
            <Skeleton className="h-10 w-full" />
          </div>
        ) : isError ? (
          <ErrorState
            title="Unable to load fraud alerts"
            message={parseApiError(error).message}
            onRetry={() => void refetch()}
          />
        ) : !data || data.content.length === 0 ? (
          <EmptyState
            title="No fraud alerts found"
            description={
              hasActiveFilters
                ? 'Try clearing or adjusting your alert filters.'
                : 'Suspicious and high-risk transactions will raise alerts here.'
            }
            action={
              hasActiveFilters ? (
                <Button type="button" variant="secondary" size="sm" onClick={handleReset}>
                  Reset filters
                </Button>
              ) : undefined
            }
          />
        ) : (
          <>
            <div className="overflow-x-auto rounded-base border border-border">
              <table className="w-full border-collapse text-left text-sm">
                <thead className="border-b border-border bg-background text-xs uppercase text-text-muted">
                  <tr>
                    <th className="px-4 py-3 font-medium">Created</th>
                    <th className="px-4 py-3 font-medium">Severity</th>
                    <th className="px-4 py-3 font-medium">Customer</th>
                    <th className="px-4 py-3 font-medium">Risk</th>
                    <th className="px-4 py-3 font-medium">Investigation</th>
                    <th className="px-4 py-3 text-right font-medium">Action</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-border bg-surface">
                  {data.content.map((alert) => (
                    <tr
                      key={alert.id}
                      onClick={() => navigate(`/admin/alerts/${alert.id}`)}
                      className="cursor-pointer hover:bg-background/60"
                    >
                      <td className="whitespace-nowrap px-4 py-3 text-xs text-text-muted">
                        {formatDateTime(alert.createdAt)}
                      </td>
                      <td className="whitespace-nowrap px-4 py-3">
                        <SeverityBadge severity={alert.severity} />
                      </td>
                      <td className="px-4 py-3 font-medium text-text">{alert.customerName}</td>
                      <td className="whitespace-nowrap px-4 py-3">
                        <div className="flex items-center gap-2">
                          <RiskBadge classification={alert.riskClassification} />
                          <RiskScoreLabel score={alert.riskScore} showCaption={false} />
                        </div>
                      </td>
                      <td className="whitespace-nowrap px-4 py-3">
                        <InvestigationStatusBadge status={alert.investigationStatus} />
                      </td>
                      <td className="px-4 py-3 text-right">
                        <Link
                          to={`/admin/alerts/${alert.id}`}
                          onClick={(e) => e.stopPropagation()}
                          className="inline-flex items-center gap-1 text-xs font-medium text-primary hover:underline"
                        >
                          Investigate
                          <ArrowRight className="h-3.5 w-3.5" aria-hidden="true" />
                        </Link>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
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
      </Card>
    </div>
  );
}
