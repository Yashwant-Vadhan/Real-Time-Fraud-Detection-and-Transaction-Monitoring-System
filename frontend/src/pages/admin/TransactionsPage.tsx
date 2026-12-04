import { useQuery } from '@tanstack/react-query';
import { Eye, RotateCcw, Search } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { adminTransactionsApi, parseApiError, queryKeys } from '../../api';
import {
  Button,
  Card,
  EmptyState,
  ErrorState,
  Input,
  Pagination,
  RiskBadge,
  RiskScoreLabel,
  Select,
  Skeleton,
  StatusBadge,
} from '../../components/ui';
import type {
  AdminTransactionFilters,
  RiskClassification,
  TransactionStatus,
  TransactionType,
} from '../../types';
import { formatDateTime, formatInr, toIsoInstant } from '../../utils/format';
import { TransactionDetailDrawer } from './TransactionDetailDrawer';

const STATUS_OPTIONS = [
  { value: 'APPROVED', label: 'Approved' },
  { value: 'FLAGGED', label: 'Flagged' },
  { value: 'BLOCKED', label: 'Blocked' },
] as const;

const CLASSIFICATION_OPTIONS = [
  { value: 'NORMAL', label: 'Normal' },
  { value: 'SUSPICIOUS', label: 'Suspicious' },
  { value: 'HIGH_RISK', label: 'High-risk' },
] as const;

const TYPE_OPTIONS = [
  { value: 'UPI', label: 'UPI' },
  { value: 'CARD', label: 'CARD' },
] as const;

const PAGE_SIZE = 20;

interface FilterDraft {
  q: string;
  status: string;
  riskClassification: string;
  transactionType: string;
  from: string;
  to: string;
}

const EMPTY_DRAFT: FilterDraft = {
  q: '',
  status: '',
  riskClassification: '',
  transactionType: '',
  from: '',
  to: '',
};

function toQueryFilters(draft: FilterDraft, page: number): AdminTransactionFilters {
  return {
    q: draft.q.trim() || undefined,
    status: (draft.status || undefined) as TransactionStatus | undefined,
    riskClassification: (draft.riskClassification || undefined) as RiskClassification | undefined,
    transactionType: (draft.transactionType || undefined) as TransactionType | undefined,
    from: toIsoInstant(draft.from, false),
    to: toIsoInstant(draft.to, true),
    page,
    size: PAGE_SIZE,
  };
}

export function TransactionsPage() {
  const [draft, setDraft] = useState<FilterDraft>(EMPTY_DRAFT);
  const [applied, setApplied] = useState<FilterDraft>(EMPTY_DRAFT);
  const [page, setPage] = useState(0);
  const [selectedId, setSelectedId] = useState<string | null>(null);

  const queryFilters = toQueryFilters(applied, page);

  const { data, isLoading, isError, error, refetch, isFetching } = useQuery({
    queryKey: queryKeys.admin.transactions(queryFilters),
    queryFn: () => adminTransactionsApi.list(queryFilters),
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
    applied.q ||
    applied.status ||
    applied.riskClassification ||
    applied.transactionType ||
    applied.from ||
    applied.to,
  );

  return (
    <div className="space-y-6">
      <header>
        <h1 className="text-xl font-semibold text-text">Transactions</h1>
        <p className="mt-1 text-sm text-text-muted">
          Search and inspect simulated transactions with full rule-based risk breakdowns.
        </p>
      </header>

      <Card title="Search &amp; filters">
        <form onSubmit={handleApply} className="grid gap-4 sm:grid-cols-2 lg:grid-cols-6">
          <Input
            label="Search"
            placeholder="Customer, email, merchant..."
            value={draft.q}
            onChange={(e) => setDraft((prev) => ({ ...prev, q: e.target.value }))}
          />
          <Select
            label="Status"
            placeholder="All statuses"
            options={STATUS_OPTIONS}
            value={draft.status}
            onChange={(e) => setDraft((prev) => ({ ...prev, status: e.target.value }))}
          />
          <Select
            label="Risk"
            placeholder="All levels"
            options={CLASSIFICATION_OPTIONS}
            value={draft.riskClassification}
            onChange={(e) => setDraft((prev) => ({ ...prev, riskClassification: e.target.value }))}
          />
          <Select
            label="Type"
            placeholder="All types"
            options={TYPE_OPTIONS}
            value={draft.transactionType}
            onChange={(e) => setDraft((prev) => ({ ...prev, transactionType: e.target.value }))}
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
          <div className="flex flex-wrap items-center gap-2 sm:col-span-2 lg:col-span-6">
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

      <Card title="Transaction list">
        {isLoading ? (
          <div className="space-y-3">
            <Skeleton className="h-10 w-full" label="Loading transactions" />
            <Skeleton className="h-10 w-full" />
            <Skeleton className="h-10 w-full" />
            <Skeleton className="h-10 w-full" />
          </div>
        ) : isError ? (
          <ErrorState
            title="Unable to load transactions"
            message={parseApiError(error).message}
            onRetry={() => void refetch()}
          />
        ) : !data || data.content.length === 0 ? (
          <EmptyState
            title="No matching transactions"
            description={
              hasActiveFilters
                ? 'Try clearing or adjusting your search and filter criteria.'
                : 'Transactions will appear here once customers submit or simulate payments.'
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
                    <th className="px-4 py-3 font-medium">Timestamp</th>
                    <th className="px-4 py-3 font-medium">Customer</th>
                    <th className="px-4 py-3 font-medium">Merchant</th>
                    <th className="px-4 py-3 text-right font-medium">Amount</th>
                    <th className="px-4 py-3 font-medium">Type &amp; Location</th>
                    <th className="px-4 py-3 font-medium">Risk</th>
                    <th className="px-4 py-3 font-medium">Status</th>
                    <th className="px-4 py-3 text-right font-medium">Inspect</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-border bg-surface">
                  {data.content.map((tx) => (
                    <tr
                      key={tx.id}
                      onClick={() => setSelectedId(tx.id)}
                      className="cursor-pointer hover:bg-background/60"
                    >
                      <td className="whitespace-nowrap px-4 py-3 text-xs text-text-muted">
                        {formatDateTime(tx.transactionTimestamp)}
                      </td>
                      <td className="px-4 py-3 font-medium text-text">
                        {tx.customerName ?? tx.customerId}
                      </td>
                      <td className="px-4 py-3 text-text">{tx.merchantName}</td>
                      <td className="tabular-money whitespace-nowrap px-4 py-3 text-right font-semibold text-text">
                        {formatInr(tx.amount)}
                      </td>
                      <td className="whitespace-nowrap px-4 py-3 text-xs text-text-muted">
                        {tx.transactionType} · {tx.location}
                      </td>
                      <td className="whitespace-nowrap px-4 py-3">
                        <div className="flex items-center gap-2">
                          <RiskBadge classification={tx.riskClassification} />
                          <RiskScoreLabel score={tx.riskScore} showCaption={false} />
                        </div>
                      </td>
                      <td className="whitespace-nowrap px-4 py-3">
                        <StatusBadge status={tx.status} />
                      </td>
                      <td className="px-4 py-3 text-right">
                        <Button
                          type="button"
                          variant="ghost"
                          size="sm"
                          onClick={(e) => {
                            e.stopPropagation();
                            setSelectedId(tx.id);
                          }}
                          icon={<Eye className="h-3.5 w-3.5" />}
                        >
                          Details
                        </Button>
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

      <TransactionDetailDrawer transactionId={selectedId} onClose={() => setSelectedId(null)} />
    </div>
  );
}
