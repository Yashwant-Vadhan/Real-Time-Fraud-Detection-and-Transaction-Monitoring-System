import { useQuery } from '@tanstack/react-query';
import { ArrowRight, FolderCheck, RotateCcw, Search } from 'lucide-react';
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
  Select,
  Skeleton,
} from '../../components/ui';
import type { ActorSummary, FraudCaseFilters, InvestigationStatus } from '../../types';
import { formatDateTime, toIsoInstant } from '../../utils/format';

const STATUS_OPTIONS = [
  { value: 'CONFIRMED_FRAUD', label: 'Confirmed Fraud' },
  { value: 'FALSE_POSITIVE', label: 'False Positive' },
  { value: 'UNDER_INVESTIGATION', label: 'Reopened (Under Investigation)' },
] as const;

const PAGE_SIZE = 20;

interface FilterDraft {
  status: string;
  from: string;
  to: string;
}

const EMPTY_DRAFT: FilterDraft = {
  status: '',
  from: '',
  to: '',
};

function toQueryFilters(draft: FilterDraft, page: number): FraudCaseFilters {
  return {
    status: (draft.status || undefined) as InvestigationStatus | undefined,
    from: toIsoInstant(draft.from, false),
    to: toIsoInstant(draft.to, true),
    page,
    size: PAGE_SIZE,
  };
}

function formatActor(actor: ActorSummary | string | null | undefined): string {
  if (!actor) {
    return '—';
  }
  return typeof actor === 'string' ? actor : actor.name;
}

export function FraudCasesPage() {
  const navigate = useNavigate();
  const [draft, setDraft] = useState<FilterDraft>(EMPTY_DRAFT);
  const [applied, setApplied] = useState<FilterDraft>(EMPTY_DRAFT);
  const [page, setPage] = useState(0);

  const queryFilters = toQueryFilters(applied, page);

  const { data, isLoading, isError, error, refetch, isFetching } = useQuery({
    queryKey: queryKeys.admin.cases(queryFilters),
    queryFn: () => adminAlertsApi.listCases(queryFilters),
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

  const hasActiveFilters = Boolean(applied.status || applied.from || applied.to);

  return (
    <div className="space-y-6">
      <header>
        <h1 className="text-xl font-semibold text-text">Fraud Cases</h1>
        <p className="mt-1 text-sm text-text-muted">
          Finalized fraud investigation cases (defaults to Confirmed Fraud and False Positive).
        </p>
      </header>

      <Card title="Filter cases">
        <form onSubmit={handleApply} className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <Select
            label="Case status"
            name="status"
            placeholder="Confirmed Fraud & False Positive"
            options={STATUS_OPTIONS}
            value={draft.status}
            onChange={(e) => setDraft((prev) => ({ ...prev, status: e.target.value }))}
          />
          <Input
            label="Decided from"
            name="from"
            type="date"
            value={draft.from}
            onChange={(e) => setDraft((prev) => ({ ...prev, from: e.target.value }))}
          />
          <Input
            label="Decided to"
            name="to"
            type="date"
            value={draft.to}
            onChange={(e) => setDraft((prev) => ({ ...prev, to: e.target.value }))}
          />
          <div className="flex items-end gap-2">
            <Button type="submit" icon={<Search className="h-4 w-4" />} loading={isFetching}>
              Apply
            </Button>
            <Button
              type="button"
              variant="secondary"
              onClick={handleReset}
              disabled={!hasActiveFilters && !draft.status && !draft.from && !draft.to}
              icon={<RotateCcw className="h-4 w-4" />}
            >
              Reset
            </Button>
          </div>
        </form>
      </Card>

      <Card
        title="Case records"
        description={
          data
            ? `${data.totalElements} case${data.totalElements === 1 ? '' : 's'} found`
            : undefined
        }
      >
        {isLoading ? (
          <div className="space-y-3">
            <Skeleton className="h-10 w-full" label="Loading fraud cases" />
            <Skeleton className="h-10 w-full" />
            <Skeleton className="h-10 w-full" />
          </div>
        ) : isError ? (
          <ErrorState
            title="Could not load fraud cases"
            message={parseApiError(error).problem.detail}
            onRetry={() => {
              void refetch();
            }}
          />
        ) : !data || data.content.length === 0 ? (
          <EmptyState
            icon={<FolderCheck className="h-8 w-8" />}
            title="No fraud cases found"
            description={
              hasActiveFilters
                ? 'Try clearing or adjusting your status and date filters.'
                : 'No alerts have been resolved into fraud cases yet.'
            }
          />
        ) : (
          <div className="space-y-4">
            <div className="overflow-x-auto">
              <table className="w-full border-collapse text-left text-sm">
                <thead>
                  <tr className="border-b border-border text-xs font-semibold uppercase tracking-wide text-text-muted">
                    <th className="px-3 py-2.5">Case #</th>
                    <th className="px-3 py-2.5">Customer</th>
                    <th className="px-3 py-2.5">Status</th>
                    <th className="px-3 py-2.5">Decided by</th>
                    <th className="px-3 py-2.5">Decided at</th>
                    <th className="px-3 py-2.5 text-right">Action</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-border">
                  {data.content.map((item) => (
                    <tr
                      key={item.id}
                      onClick={() => navigate(`/admin/cases/${item.id}`)}
                      className="cursor-pointer transition-colors hover:bg-background"
                    >
                      <td className="px-3 py-3 font-semibold tabular-nums text-text">
                        #{item.caseNumber}
                      </td>
                      <td className="px-3 py-3 font-medium text-text">{item.customerName}</td>
                      <td className="px-3 py-3">
                        <InvestigationStatusBadge status={item.status} />
                      </td>
                      <td className="px-3 py-3 text-text">{formatActor(item.decidedBy)}</td>
                      <td className="px-3 py-3 text-xs text-text-muted">
                        {formatDateTime(item.decidedAt)}
                      </td>
                      <td className="px-3 py-3 text-right" onClick={(e) => e.stopPropagation()}>
                        <Link
                          to={`/admin/cases/${item.id}`}
                          className="inline-flex items-center gap-1 text-xs font-medium text-primary hover:underline"
                        >
                          View case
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
          </div>
        )}
      </Card>
    </div>
  );
}
