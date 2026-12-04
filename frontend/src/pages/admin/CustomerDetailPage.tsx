import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  ArrowLeft,
  Ban,
  CheckCircle2,
  CreditCard,
  RotateCcw,
  ShieldAlert,
  Wallet,
} from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Link, useParams } from 'react-router-dom';
import { adminCustomersApi, parseApiError, queryKeys } from '../../api';
import {
  Badge,
  Button,
  Card,
  EmptyState,
  ErrorState,
  Modal,
  Pagination,
  RiskBadge,
  RiskScoreLabel,
  Select,
  Skeleton,
  StatCard,
  StatusBadge,
} from '../../components/ui';
import { useToast } from '../../hooks/useToast';
import type {
  CustomerTransactionFilters,
  RiskClassification,
  TransactionStatus,
  TransactionType,
} from '../../types';
import { formatDateTime, formatInr } from '../../utils/format';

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
  { value: 'CARD', label: 'Card' },
] as const;

const PAGE_SIZE = 20;

interface TxFilterDraft {
  status: string;
  riskClassification: string;
  transactionType: string;
}

const EMPTY_DRAFT: TxFilterDraft = {
  status: '',
  riskClassification: '',
  transactionType: '',
};

function toTxFilters(draft: TxFilterDraft, page: number): CustomerTransactionFilters {
  return {
    status: (draft.status || undefined) as TransactionStatus | undefined,
    riskClassification: (draft.riskClassification || undefined) as RiskClassification | undefined,
    transactionType: (draft.transactionType || undefined) as TransactionType | undefined,
    page,
    size: PAGE_SIZE,
    sort: 'transactionTimestamp,desc',
  };
}

export function CustomerDetailPage() {
  const { customerId = '' } = useParams<{ customerId: string }>();
  const queryClient = useQueryClient();
  const { pushToast } = useToast();
  const [draft, setDraft] = useState<TxFilterDraft>(EMPTY_DRAFT);
  const [applied, setApplied] = useState<TxFilterDraft>(EMPTY_DRAFT);
  const [page, setPage] = useState(0);
  const [confirmOpen, setConfirmOpen] = useState(false);

  const detailQuery = useQuery({
    queryKey: queryKeys.admin.customerDetail(customerId),
    queryFn: () => adminCustomersApi.getById(customerId),
    enabled: Boolean(customerId),
  });

  const statusMutation = useMutation({
    mutationFn: (enabled: boolean) => adminCustomersApi.updateStatus(customerId, { enabled }),
    onSuccess: (updated) => {
      setConfirmOpen(false);
      pushToast(
        'success',
        updated.enabled ? 'Customer account enabled.' : 'Customer account disabled.',
      );
      void queryClient.invalidateQueries({ queryKey: ['admin', 'customers'] });
    },
    onError: (error) => {
      setConfirmOpen(false);
      pushToast('error', parseApiError(error).problem.detail);
    },
  });

  const txFilters = toTxFilters(applied, page);
  const txQuery = useQuery({
    queryKey: queryKeys.admin.customerTransactions(customerId, txFilters),
    queryFn: () => adminCustomersApi.listTransactions(customerId, txFilters),
    enabled: Boolean(customerId),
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

  if (detailQuery.isLoading) {
    return (
      <div className="space-y-6">
        <Skeleton className="h-8 w-48" label="Loading customer details" />
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <Skeleton className="h-24 w-full" />
          <Skeleton className="h-24 w-full" />
          <Skeleton className="h-24 w-full" />
          <Skeleton className="h-24 w-full" />
        </div>
      </div>
    );
  }

  if (detailQuery.isError || !detailQuery.data) {
    return (
      <div className="space-y-4">
        <Link
          to="/admin/customers"
          className="inline-flex items-center gap-1.5 text-sm font-medium text-primary hover:underline"
        >
          <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          Back to customers
        </Link>
        <ErrorState
          title="Could not load customer"
          message={parseApiError(detailQuery.error).problem.detail}
          onRetry={() => {
            void detailQuery.refetch();
          }}
        />
      </div>
    );
  }

  const customer = detailQuery.data;
  const hasActiveFilters = Boolean(
    applied.status || applied.riskClassification || applied.transactionType,
  );

  return (
    <div className="space-y-6">
      <div>
        <Link
          to="/admin/customers"
          className="inline-flex items-center gap-1.5 text-sm font-medium text-primary hover:underline"
        >
          <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          Back to customers
        </Link>
        <div className="mt-2 flex flex-wrap items-center justify-between gap-4">
          <div>
            <div className="flex flex-wrap items-center gap-2.5">
              <h1 className="text-xl font-semibold text-text">{customer.name}</h1>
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
            </div>
            <p className="mt-1 text-sm text-text-muted">
              {customer.email} · Registered location: {customer.registeredLocation} · Joined{' '}
              {formatDateTime(customer.createdAt)} · Last login:{' '}
              {customer.lastLoginAt ? formatDateTime(customer.lastLoginAt) : 'Never'}
            </p>
          </div>
          <Button
            type="button"
            variant={customer.enabled ? 'danger' : 'primary'}
            onClick={() => setConfirmOpen(true)}
          >
            {customer.enabled ? 'Disable account' : 'Enable account'}
          </Button>
        </div>
      </div>

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <StatCard
          label="Total transactions"
          value={customer.transactionCount}
          icon={<CreditCard className="h-5 w-5" />}
        />
        <StatCard
          label="Approved spend"
          value={formatInr(customer.stats.totalApprovedAmount)}
          tone="normal"
          icon={<Wallet className="h-5 w-5" />}
        />
        <StatCard
          label="Total alerts"
          value={customer.alertCount}
          tone={customer.alertCount > 0 ? 'suspicious' : 'default'}
          icon={<ShieldAlert className="h-5 w-5" />}
        />
        <StatCard
          label="Blocked / High-risk"
          value={customer.stats.byStatus.blocked}
          tone={customer.stats.byStatus.blocked > 0 ? 'high-risk' : 'default'}
          icon={<ShieldAlert className="h-5 w-5" />}
        />
      </div>

      <div className="grid gap-6 lg:grid-cols-2">
        <Card title="By risk classification">
          <div className="grid grid-cols-3 gap-4 text-center">
            <div className="rounded-base border border-border bg-background p-3">
              <div className="mb-1.5 flex justify-center">
                <RiskBadge classification="NORMAL" />
              </div>
              <p className="text-xl font-semibold tabular-nums text-text">
                {customer.stats.byClassification.normal}
              </p>
            </div>
            <div className="rounded-base border border-border bg-background p-3">
              <div className="mb-1.5 flex justify-center">
                <RiskBadge classification="SUSPICIOUS" />
              </div>
              <p className="text-xl font-semibold tabular-nums text-text">
                {customer.stats.byClassification.suspicious}
              </p>
            </div>
            <div className="rounded-base border border-border bg-background p-3">
              <div className="mb-1.5 flex justify-center">
                <RiskBadge classification="HIGH_RISK" />
              </div>
              <p className="text-xl font-semibold tabular-nums text-text">
                {customer.stats.byClassification.highRisk}
              </p>
            </div>
          </div>
        </Card>

        <Card title="By transaction status">
          <div className="grid grid-cols-3 gap-4 text-center">
            <div className="rounded-base border border-border bg-background p-3">
              <div className="mb-1.5 flex justify-center">
                <StatusBadge status="APPROVED" />
              </div>
              <p className="text-xl font-semibold tabular-nums text-text">
                {customer.stats.byStatus.approved}
              </p>
            </div>
            <div className="rounded-base border border-border bg-background p-3">
              <div className="mb-1.5 flex justify-center">
                <StatusBadge status="FLAGGED" />
              </div>
              <p className="text-xl font-semibold tabular-nums text-text">
                {customer.stats.byStatus.flagged}
              </p>
            </div>
            <div className="rounded-base border border-border bg-background p-3">
              <div className="mb-1.5 flex justify-center">
                <StatusBadge status="BLOCKED" />
              </div>
              <p className="text-xl font-semibold tabular-nums text-text">
                {customer.stats.byStatus.blocked}
              </p>
            </div>
          </div>
        </Card>
      </div>

      <Card title="Transaction history">
        <form onSubmit={handleApply} className="mb-4 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <Select
            label="Status"
            name="status"
            placeholder="All statuses"
            options={STATUS_OPTIONS}
            value={draft.status}
            onChange={(e) => setDraft((prev) => ({ ...prev, status: e.target.value }))}
          />
          <Select
            label="Risk classification"
            name="riskClassification"
            placeholder="All classifications"
            options={CLASSIFICATION_OPTIONS}
            value={draft.riskClassification}
            onChange={(e) => setDraft((prev) => ({ ...prev, riskClassification: e.target.value }))}
          />
          <Select
            label="Type"
            name="transactionType"
            placeholder="All types"
            options={TYPE_OPTIONS}
            value={draft.transactionType}
            onChange={(e) => setDraft((prev) => ({ ...prev, transactionType: e.target.value }))}
          />
          <div className="flex items-end gap-2">
            <Button type="submit" loading={txQuery.isFetching}>
              Apply
            </Button>
            <Button
              type="button"
              variant="secondary"
              onClick={handleReset}
              disabled={
                !hasActiveFilters &&
                !draft.status &&
                !draft.riskClassification &&
                !draft.transactionType
              }
              icon={<RotateCcw className="h-4 w-4" />}
            >
              Reset
            </Button>
          </div>
        </form>

        {txQuery.isLoading ? (
          <div className="space-y-3">
            <Skeleton className="h-10 w-full" label="Loading customer transactions" />
            <Skeleton className="h-10 w-full" />
          </div>
        ) : txQuery.isError ? (
          <ErrorState
            title="Could not load transactions"
            message={parseApiError(txQuery.error).problem.detail}
            onRetry={() => {
              void txQuery.refetch();
            }}
          />
        ) : !txQuery.data || txQuery.data.content.length === 0 ? (
          <EmptyState
            icon={<CreditCard className="h-8 w-8" />}
            title="No transactions found"
            description="No transactions match the selected filters for this customer."
          />
        ) : (
          <div className="space-y-4">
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
                  {txQuery.data.content.map((tx) => (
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

            <Pagination
              page={txQuery.data.page}
              totalPages={txQuery.data.totalPages}
              totalElements={txQuery.data.totalElements}
              size={txQuery.data.size}
              onPageChange={setPage}
            />
          </div>
        )}
      </Card>

      <Modal
        isOpen={confirmOpen}
        onClose={() => setConfirmOpen(false)}
        title={customer.enabled ? 'Disable customer account' : 'Enable customer account'}
        footer={
          <>
            <Button
              type="button"
              variant="secondary"
              onClick={() => setConfirmOpen(false)}
              disabled={statusMutation.isPending}
            >
              Cancel
            </Button>
            <Button
              type="button"
              variant={customer.enabled ? 'danger' : 'primary'}
              loading={statusMutation.isPending}
              onClick={() => statusMutation.mutate(!customer.enabled)}
            >
              {customer.enabled ? 'Disable' : 'Enable'}
            </Button>
          </>
        }
      >
        <p className="text-sm text-text-muted">
          {customer.enabled
            ? `Disable ${customer.name} (${customer.email})? Active tokens will be rejected immediately and any running automatic simulation will stop.`
            : `Re-enable ${customer.name} (${customer.email})? The customer will be able to sign in and submit transactions again.`}
        </p>
      </Modal>
    </div>
  );
}
