import { useQuery } from '@tanstack/react-query';
import {
  Activity,
  AlertTriangle,
  ArrowRight,
  Bell,
  CheckCircle2,
  ShieldAlert,
  ShieldCheck,
} from 'lucide-react';
import { Link, useNavigate } from 'react-router-dom';
import { customerApi, parseApiError, queryKeys } from '../../api';
import { RiskDistributionChart, SpendTrendChart } from '../../components/charts';
import {
  Badge,
  Card,
  EmptyState,
  ErrorState,
  RiskBadge,
  Skeleton,
  StatCard,
  StatusBadge,
  Table,
  type TableColumn,
} from '../../components/ui';
import type { TransactionResponse } from '../../types';
import { formatDateTime, formatInr } from '../../utils/format';

export function OverviewPage() {
  const navigate = useNavigate();

  const { data, isLoading, isError, error, refetch } = useQuery({
    queryKey: queryKeys.customer.overview,
    queryFn: () => customerApi.getOverview(),
  });

  const recentColumns: readonly TableColumn<TransactionResponse>[] = [
    {
      key: 'timestamp',
      header: 'Date',
      render: (tx) => (
        <span className="whitespace-nowrap text-text-muted">
          {formatDateTime(tx.transactionTimestamp)}
        </span>
      ),
    },
    {
      key: 'merchant',
      header: 'Merchant',
      render: (tx) => <span className="font-medium text-text">{tx.merchantName}</span>,
    },
    {
      key: 'amount',
      header: 'Amount',
      align: 'right',
      render: (tx) => (
        <span className="tabular-money font-medium text-text">{formatInr(tx.amount)}</span>
      ),
    },
    {
      key: 'type',
      header: 'Type',
      render: (tx) => <span className="text-text-muted">{tx.transactionType}</span>,
    },
    {
      key: 'location',
      header: 'Location',
      render: (tx) => <span className="text-text-muted">{tx.location}</span>,
    },
    {
      key: 'risk',
      header: 'Risk',
      render: (tx) => <RiskBadge classification={tx.riskClassification} />,
    },
    {
      key: 'status',
      header: 'Status',
      render: (tx) => <StatusBadge status={tx.status} />,
    },
  ];

  if (isLoading) {
    return (
      <div className="space-y-6">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <Skeleton className="h-8 w-56" label="Loading overview title" />
          <Skeleton className="h-7 w-64" label="Loading indicators" />
        </div>
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <Skeleton className="h-28 w-full" label="Loading total stat" />
          <Skeleton className="h-28 w-full" label="Loading approved stat" />
          <Skeleton className="h-28 w-full" label="Loading flagged stat" />
          <Skeleton className="h-28 w-full" label="Loading blocked stat" />
        </div>
        <div className="grid gap-5 lg:grid-cols-2">
          <Skeleton className="h-80 w-full" label="Loading risk distribution chart" />
          <Skeleton className="h-80 w-full" label="Loading 14-day trend chart" />
        </div>
        <Skeleton className="h-64 w-full" label="Loading recent transactions" />
      </div>
    );
  }

  if (isError) {
    return (
      <ErrorState
        title="Unable to load personal overview"
        message={parseApiError(error).message}
        onRetry={() => void refetch()}
      />
    );
  }

  if (!data) {
    return (
      <EmptyState
        title="No overview data available"
        description="Submit a transaction in the simulator to see your activity summary."
        icon={<Activity className="h-6 w-6" />}
      />
    );
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold text-text">Personal Overview</h1>
          <p className="mt-1 text-sm text-text-muted">
            Summary of your transaction activity, risk distribution, and active alerts.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <Badge
            tone={data.unreadNotifications > 0 ? 'info' : 'neutral'}
            icon={<Bell className="h-3.5 w-3.5" />}
            label={`${data.unreadNotifications} unread notification${data.unreadNotifications === 1 ? '' : 's'}`}
          />
          <Link to="/customer/alerts" className="focus:outline-none">
            <Badge
              tone={data.openAlerts > 0 ? 'suspicious' : 'normal'}
              icon={<ShieldCheck className="h-3.5 w-3.5" />}
              label={`${data.openAlerts} open alert${data.openAlerts === 1 ? '' : 's'}`}
            />
          </Link>
        </div>
      </div>

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <StatCard
          label="Total Transactions"
          value={data.totals.total}
          helperText={`Approved spend: ${formatInr(data.totalApprovedAmount)}`}
          icon={<Activity className="h-5 w-5" />}
          tone="default"
        />
        <StatCard
          label="Approved"
          value={data.totals.approved}
          icon={<CheckCircle2 className="h-5 w-5" />}
          tone="normal"
        />
        <StatCard
          label="Flagged"
          value={data.totals.flagged}
          icon={<AlertTriangle className="h-5 w-5" />}
          tone="suspicious"
        />
        <StatCard
          label="Blocked"
          value={data.totals.blocked}
          icon={<ShieldAlert className="h-5 w-5" />}
          tone="high-risk"
        />
      </div>

      <div className="grid gap-5 lg:grid-cols-2">
        <RiskDistributionChart
          data={data.riskDistribution.map((item) => ({
            classification: item.classification,
            count: item.count,
          }))}
        />
        <SpendTrendChart
          data={data.trend.map((point) => ({
            date: point.date,
            count: point.count,
            amount: point.amount,
          }))}
        />
      </div>

      <Card
        title="Recent Transactions"
        description="Your 5 most recent transactions."
        action={
          <Link
            to="/customer/transactions"
            className="inline-flex items-center gap-1 text-xs font-medium text-primary hover:underline"
          >
            View all
            <ArrowRight className="h-3.5 w-3.5" aria-hidden="true" />
          </Link>
        }
      >
        {data.recentTransactions.length === 0 ? (
          <EmptyState
            title="No transactions yet"
            description="Head to the Transaction Simulator to create your first simulated payment."
            icon={<Activity className="h-6 w-6" />}
            action={
              <Link
                to="/customer/simulator"
                className="inline-flex items-center gap-1.5 rounded-base bg-primary px-4 py-2 text-xs font-medium text-surface hover:bg-primary-hover"
              >
                Open Simulator
                <ArrowRight className="h-3.5 w-3.5" aria-hidden="true" />
              </Link>
            }
          />
        ) : (
          <Table
            columns={recentColumns}
            data={data.recentTransactions}
            rowKey={(tx) => tx.id}
            caption="Recent 5 transactions"
            onRowClick={() => navigate('/customer/transactions')}
          />
        )}
      </Card>
    </div>
  );
}
