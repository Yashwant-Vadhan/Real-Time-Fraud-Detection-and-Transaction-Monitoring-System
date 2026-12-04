import { useQuery } from '@tanstack/react-query';
import {
  AlertTriangle,
  CreditCard,
  ExternalLink,
  Filter,
  PlusCircle,
  Receipt,
  RotateCcw,
  ShieldCheck,
  Smartphone,
} from 'lucide-react';
import { useMemo, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { customerApi, parseApiError, queryKeys } from '../../api';
import {
  Badge,
  Button,
  Card,
  Drawer,
  EmptyState,
  ErrorState,
  Input,
  Pagination,
  RiskBadge,
  RiskScoreLabel,
  Select,
  Skeleton,
  StatusBadge,
  Table,
  type TableColumn,
} from '../../components/ui';
import type {
  CustomerTransactionFilters,
  RiskClassification,
  TransactionResponse,
  TransactionSource,
  TransactionStatus,
  TransactionType,
} from '../../types';
import { formatDateTime, formatInr, toIsoInstant } from '../../utils/format';

const STATUS_OPTIONS = [
  { value: '', label: 'All statuses' },
  { value: 'APPROVED', label: 'Approved' },
  { value: 'FLAGGED', label: 'Flagged' },
  { value: 'BLOCKED', label: 'Blocked' },
] as const;

const RISK_OPTIONS = [
  { value: '', label: 'All risk levels' },
  { value: 'NORMAL', label: 'Normal' },
  { value: 'SUSPICIOUS', label: 'Suspicious' },
  { value: 'HIGH_RISK', label: 'High Risk' },
] as const;

const TYPE_OPTIONS = [
  { value: '', label: 'All types' },
  { value: 'UPI', label: 'UPI' },
  { value: 'CARD', label: 'Card' },
] as const;

const SORT_OPTIONS = [
  { value: 'transactionTimestamp,desc', label: 'Newest first' },
  { value: 'transactionTimestamp,asc', label: 'Oldest first' },
  { value: 'amount,desc', label: 'Highest amount' },
  { value: 'riskScore,desc', label: 'Highest risk score' },
] as const;

const PAGE_SIZE_OPTIONS = [
  { value: '10', label: '10 per page' },
  { value: '20', label: '20 per page' },
  { value: '50', label: '50 per page' },
] as const;

const SOURCE_LABELS: Record<TransactionSource, string> = {
  MANUAL: 'Manual',
  AUTO_SIMULATION: 'Auto simulation',
  FRAUD_SCENARIO: 'Fraud scenario',
};

function isTransactionStatus(value: string): value is TransactionStatus {
  return value === 'APPROVED' || value === 'FLAGGED' || value === 'BLOCKED';
}

function isRiskClassification(value: string): value is RiskClassification {
  return value === 'NORMAL' || value === 'SUSPICIOUS' || value === 'HIGH_RISK';
}

function isTransactionType(value: string): value is TransactionType {
  return value === 'UPI' || value === 'CARD';
}

export function TransactionsPage() {
  const navigate = useNavigate();

  const [statusFilter, setStatusFilter] = useState<string>('');
  const [riskFilter, setRiskFilter] = useState<string>('');
  const [typeFilter, setTypeFilter] = useState<string>('');
  const [fromDate, setFromDate] = useState<string>('');
  const [toDate, setToDate] = useState<string>('');
  const [sort, setSort] = useState<string>('transactionTimestamp,desc');
  const [page, setPage] = useState<number>(0);
  const [size, setSize] = useState<number>(20);
  const [selectedTransactionId, setSelectedTransactionId] = useState<string | null>(null);

  const hasActiveFilters = Boolean(
    statusFilter ||
    riskFilter ||
    typeFilter ||
    fromDate ||
    toDate ||
    sort !== 'transactionTimestamp,desc',
  );

  const queryFilters: CustomerTransactionFilters = useMemo(
    () => ({
      status: isTransactionStatus(statusFilter) ? statusFilter : undefined,
      riskClassification: isRiskClassification(riskFilter) ? riskFilter : undefined,
      transactionType: isTransactionType(typeFilter) ? typeFilter : undefined,
      from: toIsoInstant(fromDate, false),
      to: toIsoInstant(toDate, true),
      page,
      size,
      sort,
    }),
    [statusFilter, riskFilter, typeFilter, fromDate, toDate, page, size, sort],
  );

  const listQuery = useQuery({
    queryKey: queryKeys.customer.transactions(queryFilters),
    queryFn: () => customerApi.listTransactions(queryFilters),
  });

  const detailQuery = useQuery({
    queryKey: queryKeys.customer.transactionDetail(selectedTransactionId ?? ''),
    queryFn: () => customerApi.getTransaction(selectedTransactionId ?? ''),
    enabled: selectedTransactionId !== null,
  });

  const handleResetFilters = () => {
    setStatusFilter('');
    setRiskFilter('');
    setTypeFilter('');
    setFromDate('');
    setToDate('');
    setSort('transactionTimestamp,desc');
    setPage(0);
  };

  const columns: readonly TableColumn<TransactionResponse>[] = useMemo(
    () => [
      {
        key: 'timestamp',
        header: 'Timestamp',
        render: (row) => (
          <span className="whitespace-nowrap text-xs text-text-muted">
            {formatDateTime(row.transactionTimestamp)}
          </span>
        ),
      },
      {
        key: 'merchant',
        header: 'Merchant & location',
        render: (row) => (
          <div>
            <p className="font-medium text-text">{row.merchantName}</p>
            <p className="text-xs text-text-muted">{row.location}</p>
          </div>
        ),
      },
      {
        key: 'type',
        header: 'Type / Source',
        render: (row) => (
          <div className="flex flex-wrap items-center gap-1.5">
            <Badge
              tone="neutral"
              icon={
                row.transactionType === 'UPI' ? (
                  <Smartphone className="h-3 w-3" />
                ) : (
                  <CreditCard className="h-3 w-3" />
                )
              }
              label={row.transactionType}
            />
            <span className="text-xs text-text-muted">{SOURCE_LABELS[row.source]}</span>
          </div>
        ),
      },
      {
        key: 'amount',
        header: 'Amount',
        align: 'right',
        render: (row) => (
          <span className="tabular-money whitespace-nowrap font-semibold text-text">
            {formatInr(row.amount)}
          </span>
        ),
      },
      {
        key: 'risk',
        header: 'Risk score (rule-based indicator)',
        render: (row) => (
          <div className="flex flex-wrap items-center gap-2">
            <RiskBadge classification={row.riskClassification} />
            <RiskScoreLabel score={row.riskScore} showCaption={false} />
          </div>
        ),
      },
      {
        key: 'status',
        header: 'Status',
        render: (row) => <StatusBadge status={row.status} />,
      },
      {
        key: 'action',
        header: '',
        align: 'right',
        render: (row) => (
          <Button
            type="button"
            variant="ghost"
            size="sm"
            onClick={(event) => {
              event.stopPropagation();
              setSelectedTransactionId(row.id);
            }}
          >
            Details
          </Button>
        ),
      },
    ],
    [],
  );

  const pageData = listQuery.data;
  const transactions = pageData?.content ?? [];
  const detail = detailQuery.data;

  return (
    <div className="space-y-6">
      <header className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <h1 className="text-xl font-semibold text-text">My Transactions</h1>
          <p className="mt-1 text-sm text-text-muted">
            Review your simulated transactions, risk scores, and customer-facing rule explanations.
          </p>
        </div>
        <Button
          type="button"
          icon={<PlusCircle className="h-4 w-4" />}
          onClick={() => navigate('/customer/simulator')}
        >
          Simulate transaction
        </Button>
      </header>

      <Card
        title="Filters"
        description="Narrow your transaction history by outcome, risk level, channel, or date range."
        action={
          hasActiveFilters ? (
            <Button
              type="button"
              variant="ghost"
              size="sm"
              icon={<RotateCcw className="h-3.5 w-3.5" />}
              onClick={handleResetFilters}
            >
              Reset filters
            </Button>
          ) : undefined
        }
      >
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-6">
          <Select
            label="Status"
            name="status"
            options={STATUS_OPTIONS}
            value={statusFilter}
            onChange={(e) => {
              setStatusFilter(e.target.value);
              setPage(0);
            }}
          />
          <Select
            label="Risk classification"
            name="riskClassification"
            options={RISK_OPTIONS}
            value={riskFilter}
            onChange={(e) => {
              setRiskFilter(e.target.value);
              setPage(0);
            }}
          />
          <Select
            label="Transaction type"
            name="transactionType"
            options={TYPE_OPTIONS}
            value={typeFilter}
            onChange={(e) => {
              setTypeFilter(e.target.value);
              setPage(0);
            }}
          />
          <Input
            label="From date"
            name="from"
            type="date"
            value={fromDate}
            onChange={(e) => {
              setFromDate(e.target.value);
              setPage(0);
            }}
          />
          <Input
            label="To date"
            name="to"
            type="date"
            value={toDate}
            onChange={(e) => {
              setToDate(e.target.value);
              setPage(0);
            }}
          />
          <Select
            label="Sort by"
            name="sort"
            options={SORT_OPTIONS}
            value={sort}
            onChange={(e) => {
              setSort(e.target.value);
              setPage(0);
            }}
          />
        </div>
      </Card>

      {listQuery.isLoading ? (
        <Card title="Transactions">
          <div className="space-y-3">
            <Skeleton className="h-10 w-full" label="Loading transactions" />
            <Skeleton className="h-12 w-full" />
            <Skeleton className="h-12 w-full" />
            <Skeleton className="h-12 w-full" />
            <Skeleton className="h-12 w-full" />
          </div>
        </Card>
      ) : listQuery.isError ? (
        <ErrorState
          title="Unable to load transactions"
          message={parseApiError(listQuery.error).problem.detail}
          onRetry={() => {
            void listQuery.refetch();
          }}
        />
      ) : transactions.length === 0 ? (
        <Card>
          <EmptyState
            icon={
              hasActiveFilters ? <Filter className="h-8 w-8" /> : <Receipt className="h-8 w-8" />
            }
            title={hasActiveFilters ? 'No matching transactions' : 'No transactions yet'}
            description={
              hasActiveFilters
                ? 'Try clearing or broadening your filters to view other simulated transactions.'
                : 'Use the Transaction Simulator to submit manual, automatic, or fraud-scenario transactions.'
            }
            action={
              hasActiveFilters ? (
                <Button type="button" variant="secondary" onClick={handleResetFilters}>
                  Clear filters
                </Button>
              ) : (
                <Button type="button" onClick={() => navigate('/customer/simulator')}>
                  Go to Simulator
                </Button>
              )
            }
          />
        </Card>
      ) : (
        <div className="space-y-2">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <p className="text-xs text-text-muted">
              Select any transaction row to inspect its customer-facing risk explanation.
            </p>
            <div className="w-40">
              <Select
                label="Rows per page"
                name="pageSize"
                options={PAGE_SIZE_OPTIONS}
                value={String(size)}
                onChange={(e) => {
                  setSize(Number(e.target.value));
                  setPage(0);
                }}
              />
            </div>
          </div>

          <Table
            columns={columns}
            data={transactions}
            rowKey={(row) => row.id}
            caption="Your simulated transactions"
            onRowClick={(row) => setSelectedTransactionId(row.id)}
          />

          {pageData && (
            <Pagination
              page={pageData.page}
              totalPages={pageData.totalPages}
              totalElements={pageData.totalElements}
              size={pageData.size}
              onPageChange={(nextPage) => setPage(nextPage)}
            />
          )}
        </div>
      )}

      <Drawer
        isOpen={selectedTransactionId !== null}
        onClose={() => setSelectedTransactionId(null)}
        title="Transaction details"
        footer={
          <Button type="button" variant="secondary" onClick={() => setSelectedTransactionId(null)}>
            Close
          </Button>
        }
      >
        {detailQuery.isLoading ? (
          <div className="space-y-4">
            <Skeleton className="h-14 w-full" label="Loading transaction details" />
            <Skeleton className="h-28 w-full" />
            <Skeleton className="h-24 w-full" />
          </div>
        ) : detailQuery.isError ? (
          <ErrorState
            title="Could not load transaction details"
            message={parseApiError(detailQuery.error).problem.detail}
            onRetry={() => {
              void detailQuery.refetch();
            }}
          />
        ) : detail ? (
          <div className="space-y-6">
            <div className="space-y-3 rounded-base border border-border bg-background p-4">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex flex-wrap items-center gap-2">
                  <StatusBadge status={detail.status} />
                  <RiskBadge classification={detail.riskClassification} />
                </div>
                <span className="tabular-money text-lg font-semibold text-text">
                  {formatInr(detail.amount)}
                </span>
              </div>
              <div className="border-t border-border pt-3">
                <RiskScoreLabel score={detail.riskScore} showCaption={true} />
              </div>
            </div>

            <dl className="grid grid-cols-2 gap-4 text-sm">
              <div>
                <dt className="text-xs font-medium text-text-muted">Merchant</dt>
                <dd className="mt-0.5 font-medium text-text">{detail.merchantName}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-text-muted">Location</dt>
                <dd className="mt-0.5 text-text">{detail.location}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-text-muted">Transaction type</dt>
                <dd className="mt-0.5 text-text">{detail.transactionType}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-text-muted">Source</dt>
                <dd className="mt-0.5 text-text">{SOURCE_LABELS[detail.source]}</dd>
              </div>
              <div className="col-span-2">
                <dt className="text-xs font-medium text-text-muted">Timestamp</dt>
                <dd className="mt-0.5 text-text">{formatDateTime(detail.transactionTimestamp)}</dd>
              </div>
              <div className="col-span-2">
                <dt className="text-xs font-medium text-text-muted">Transaction ID</dt>
                <dd className="mt-0.5 break-all font-mono text-xs text-text-muted">{detail.id}</dd>
              </div>
            </dl>

            <section
              aria-labelledby="risk-explanation-heading"
              className="space-y-3 border-t border-border pt-4"
            >
              <div className="flex items-center justify-between gap-2">
                <h3
                  id="risk-explanation-heading"
                  className="text-xs font-semibold uppercase tracking-wide text-text-muted"
                >
                  Risk explanation
                </h3>
                <span className="text-xs text-text-muted">
                  Assessed {formatDateTime(detail.riskAssessment.assessedAt)}
                </span>
              </div>

              {detail.riskAssessment.triggeredRules.length === 0 ? (
                <div className="flex items-center gap-2 rounded-base border border-border bg-background px-3.5 py-3 text-sm text-text-muted">
                  <ShieldCheck className="h-4 w-4 shrink-0 text-normal" aria-hidden="true" />
                  <span>No detection rules were triggered for this transaction.</span>
                </div>
              ) : (
                <ul className="space-y-2.5">
                  {detail.riskAssessment.triggeredRules.map((rule) => (
                    <li
                      key={rule.ruleCode}
                      className="rounded-base border border-border bg-background px-3.5 py-3"
                    >
                      <p className="text-sm font-semibold text-text">{rule.ruleName}</p>
                      <p className="mt-1 text-xs text-text-muted">{rule.customerSummary}</p>
                    </li>
                  ))}
                </ul>
              )}
            </section>

            <section aria-labelledby="alert-status-heading" className="border-t border-border pt-4">
              <h3
                id="alert-status-heading"
                className="text-xs font-semibold uppercase tracking-wide text-text-muted"
              >
                Associated alert
              </h3>
              {detail.alertId ? (
                <div className="mt-2 flex flex-wrap items-center justify-between gap-3 rounded-base border border-suspicious/40 bg-suspicious-soft px-3.5 py-3">
                  <div className="flex items-center gap-2 text-sm text-suspicious">
                    <AlertTriangle className="h-4 w-4 shrink-0" aria-hidden="true" />
                    <span className="font-medium">An alert was raised for this transaction.</span>
                  </div>
                  <Link
                    to="/customer/alerts"
                    state={{ alertId: detail.alertId }}
                    onClick={() => setSelectedTransactionId(null)}
                    className="inline-flex items-center gap-1 text-xs font-semibold text-primary hover:text-primary-hover hover:underline"
                  >
                    View in My Alerts
                    <ExternalLink className="h-3.5 w-3.5" aria-hidden="true" />
                  </Link>
                </div>
              ) : (
                <p className="mt-2 text-sm text-text-muted">
                  No fraud alert was generated for this transaction.
                </p>
              )}
            </section>
          </div>
        ) : null}
      </Drawer>
    </div>
  );
}
