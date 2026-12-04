import { useQuery } from '@tanstack/react-query';
import { ArrowRight, Ban, CheckCircle2, RotateCcw, Search, Users } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { adminCustomersApi, parseApiError, queryKeys } from '../../api';
import {
  Badge,
  Button,
  Card,
  EmptyState,
  ErrorState,
  Input,
  Pagination,
  Select,
  Skeleton,
} from '../../components/ui';
import type { AdminCustomerFilters } from '../../types';
import { formatDateTime } from '../../utils/format';

const ENABLED_OPTIONS = [
  { value: 'true', label: 'Enabled' },
  { value: 'false', label: 'Disabled' },
] as const;

const PAGE_SIZE = 20;

interface FilterDraft {
  q: string;
  enabled: string;
}

const EMPTY_DRAFT: FilterDraft = {
  q: '',
  enabled: '',
};

function toQueryFilters(draft: FilterDraft, page: number): AdminCustomerFilters {
  let enabled: boolean | undefined;
  if (draft.enabled === 'true') {
    enabled = true;
  } else if (draft.enabled === 'false') {
    enabled = false;
  }
  return {
    q: draft.q.trim() || undefined,
    enabled,
    page,
    size: PAGE_SIZE,
    sort: 'createdAt,desc',
  };
}

export function CustomersPage() {
  const navigate = useNavigate();
  const [draft, setDraft] = useState<FilterDraft>(EMPTY_DRAFT);
  const [applied, setApplied] = useState<FilterDraft>(EMPTY_DRAFT);
  const [page, setPage] = useState(0);

  const queryFilters = toQueryFilters(applied, page);

  const { data, isLoading, isError, error, refetch, isFetching } = useQuery({
    queryKey: queryKeys.admin.customers(queryFilters),
    queryFn: () => adminCustomersApi.list(queryFilters),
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

  const hasActiveFilters = Boolean(applied.q.trim() || applied.enabled);

  return (
    <div className="space-y-6">
      <header>
        <h1 className="text-xl font-semibold text-text">Customers</h1>
        <p className="mt-1 text-sm text-text-muted">
          Browse registered customer accounts, filter by status, and inspect transaction statistics.
        </p>
      </header>

      <Card title="Filter customers">
        <form onSubmit={handleApply} className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <div className="sm:col-span-2">
            <Input
              label="Search name or email"
              name="q"
              type="search"
              placeholder="e.g. Asha or asha@example.com"
              value={draft.q}
              onChange={(e) => setDraft((prev) => ({ ...prev, q: e.target.value }))}
            />
          </div>

          <Select
            label="Account status"
            name="enabled"
            placeholder="All statuses"
            options={ENABLED_OPTIONS}
            value={draft.enabled}
            onChange={(e) => setDraft((prev) => ({ ...prev, enabled: e.target.value }))}
          />

          <div className="flex items-end gap-2">
            <Button type="submit" icon={<Search className="h-4 w-4" />} loading={isFetching}>
              Apply
            </Button>
            <Button
              type="button"
              variant="secondary"
              onClick={handleReset}
              disabled={!hasActiveFilters && !draft.q && !draft.enabled}
              icon={<RotateCcw className="h-4 w-4" />}
            >
              Reset
            </Button>
          </div>
        </form>
      </Card>

      <Card
        title="Customer directory"
        description={
          data
            ? `${data.totalElements} customer${data.totalElements === 1 ? '' : 's'} found`
            : undefined
        }
      >
        {isLoading ? (
          <div className="space-y-3">
            <Skeleton className="h-10 w-full" label="Loading customers" />
            <Skeleton className="h-10 w-full" />
            <Skeleton className="h-10 w-full" />
          </div>
        ) : isError ? (
          <ErrorState
            title="Could not load customers"
            message={parseApiError(error).problem.detail}
            onRetry={() => {
              void refetch();
            }}
          />
        ) : !data || data.content.length === 0 ? (
          <EmptyState
            icon={<Users className="h-8 w-8" />}
            title="No customers found"
            description={
              hasActiveFilters
                ? 'Try clearing or adjusting your search and status filters.'
                : 'No customer accounts have been registered yet.'
            }
          />
        ) : (
          <div className="space-y-4">
            <div className="overflow-x-auto">
              <table className="w-full border-collapse text-left text-sm">
                <thead>
                  <tr className="border-b border-border text-xs font-semibold uppercase tracking-wide text-text-muted">
                    <th className="px-3 py-2.5">Customer</th>
                    <th className="px-3 py-2.5">Location</th>
                    <th className="px-3 py-2.5">Account</th>
                    <th className="px-3 py-2.5 text-right">Transactions</th>
                    <th className="px-3 py-2.5 text-right">Alerts</th>
                    <th className="px-3 py-2.5">Joined</th>
                    <th className="px-3 py-2.5 text-right">Action</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-border">
                  {data.content.map((customer) => (
                    <tr
                      key={customer.id}
                      onClick={() => navigate(`/admin/customers/${customer.id}`)}
                      className="cursor-pointer transition-colors hover:bg-background"
                    >
                      <td className="px-3 py-3">
                        <div className="font-medium text-text">{customer.name}</div>
                        <div className="text-xs text-text-muted">{customer.email}</div>
                      </td>
                      <td className="px-3 py-3 text-text">{customer.registeredLocation}</td>
                      <td className="px-3 py-3">
                        <Badge
                          tone={customer.enabled ? 'normal' : 'high-risk'}
                          icon={
                            customer.enabled ? (
                              <CheckCircle2 className="h-3.5 w-3.5" />
                            ) : (
                              <Ban className="h-3.5 w-3.5" />
                            )
                          }
                          label={customer.enabled ? 'Enabled' : 'Disabled'}
                        />
                      </td>
                      <td className="px-3 py-3 text-right font-medium tabular-nums text-text">
                        {customer.transactionCount}
                      </td>
                      <td className="px-3 py-3 text-right font-medium tabular-nums text-text">
                        {customer.alertCount}
                      </td>
                      <td className="px-3 py-3 text-xs text-text-muted">
                        {formatDateTime(customer.createdAt)}
                      </td>
                      <td className="px-3 py-3 text-right" onClick={(e) => e.stopPropagation()}>
                        <Link
                          to={`/admin/customers/${customer.id}`}
                          className="inline-flex items-center gap-1 text-xs font-medium text-primary hover:underline"
                        >
                          Details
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
