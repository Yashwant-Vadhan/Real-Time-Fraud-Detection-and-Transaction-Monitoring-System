import { useQuery } from '@tanstack/react-query';
import {
  Activity,
  AlertTriangle,
  ArrowRight,
  Ban,
  BellRing,
  ShieldAlert,
  ShieldCheck,
} from 'lucide-react';
import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { adminAlertsApi, adminAnalyticsApi, parseApiError, queryKeys } from '../../api';
import { ActivityTrendChart, RiskDistributionChart } from '../../components/charts';
import {
  Button,
  Card,
  EmptyState,
  ErrorState,
  InvestigationStatusBadge,
  RiskBadge,
  RiskScoreLabel,
  SeverityBadge,
  Skeleton,
  StatCard,
} from '../../components/ui';
import { formatDateTime } from '../../utils/format';

const DAY_OPTIONS = [7, 14, 30] as const;

export function OverviewPage() {
  const navigate = useNavigate();
  const [days, setDays] = useState<number>(14);

  const summaryQuery = useQuery({
    queryKey: queryKeys.admin.analyticsSummary(),
    queryFn: () => adminAnalyticsApi.getSummary(),
  });

  const distributionQuery = useQuery({
    queryKey: queryKeys.admin.riskDistribution(),
    queryFn: () => adminAnalyticsApi.getRiskDistribution(),
  });

  const trendQuery = useQuery({
    queryKey: queryKeys.admin.trend(days),
    queryFn: () => adminAnalyticsApi.getTrend(days),
  });

  const recentAlertsQuery = useQuery({
    queryKey: queryKeys.admin.alerts({ page: 0, size: 5, sort: 'createdAt,desc' }),
    queryFn: () => adminAlertsApi.listAlerts({ page: 0, size: 5, sort: 'createdAt,desc' }),
  });

  const daysSelector = (
    <div
      className="inline-flex rounded-base border border-border bg-background p-0.5"
      role="group"
      aria-label="Trend window"
    >
      {DAY_OPTIONS.map((option) => (
        <Button
          key={option}
          type="button"
          size="sm"
          variant={days === option ? 'primary' : 'ghost'}
          onClick={() => setDays(option)}
        >
          {option}d
        </Button>
      ))}
    </div>
  );

  return (
    <div className="space-y-6">
      <header>
        <h1 className="text-xl font-semibold text-text">Admin Overview</h1>
        <p className="mt-1 text-sm text-text-muted">
          System-wide transaction screening totals, risk distribution, and recent alerts.
        </p>
      </header>

      {summaryQuery.isLoading ? (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-6">
          {Array.from({ length: 6 }).map((_, idx) => (
            <Skeleton
              key={idx}
              className="h-28 w-full"
              label={idx === 0 ? 'Loading summary' : undefined}
            />
          ))}
        </div>
      ) : summaryQuery.isError ? (
        <ErrorState
          title="Unable to load summary metrics"
          message={parseApiError(summaryQuery.error).message}
          onRetry={() => void summaryQuery.refetch()}
        />
      ) : summaryQuery.data ? (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-6">
          <StatCard
            label="Total"
            value={summaryQuery.data.totalTransactions}
            icon={<Activity className="h-5 w-5" />}
            tone="default"
          />
          <StatCard
            label="Normal"
            value={summaryQuery.data.normal}
            icon={<ShieldCheck className="h-5 w-5" />}
            tone="normal"
          />
          <StatCard
            label="Suspicious"
            value={summaryQuery.data.suspicious}
            icon={<AlertTriangle className="h-5 w-5" />}
            tone="suspicious"
          />
          <StatCard
            label="High-risk"
            value={summaryQuery.data.highRisk}
            icon={<ShieldAlert className="h-5 w-5" />}
            tone="high-risk"
          />
          <StatCard
            label="Blocked"
            value={summaryQuery.data.blocked}
            icon={<Ban className="h-5 w-5" />}
            tone="high-risk"
          />
          <StatCard
            label="Open alerts"
            value={summaryQuery.data.openAlerts}
            icon={<BellRing className="h-5 w-5" />}
            tone="info"
          />
        </div>
      ) : null}

      <div className="grid gap-6 lg:grid-cols-2">
        <RiskDistributionChart
          data={[...(distributionQuery.data ?? [])]}
          isLoading={distributionQuery.isLoading}
          error={distributionQuery.isError ? parseApiError(distributionQuery.error).message : null}
          onRetry={() => void distributionQuery.refetch()}
        />
        <ActivityTrendChart
          data={[...(trendQuery.data ?? [])]}
          description={`Daily transaction volume over the last ${days} days`}
          action={daysSelector}
          isLoading={trendQuery.isLoading}
          error={trendQuery.isError ? parseApiError(trendQuery.error).message : null}
          onRetry={() => void trendQuery.refetch()}
        />
      </div>

      <Card
        title="Recent alerts"
        description="Latest five flagged or blocked transactions requiring review"
        action={
          <Link
            to="/admin/alerts"
            className="inline-flex items-center gap-1 text-xs font-medium text-primary hover:underline"
          >
            View all alerts
            <ArrowRight className="h-3.5 w-3.5" aria-hidden="true" />
          </Link>
        }
      >
        {recentAlertsQuery.isLoading ? (
          <div className="space-y-3">
            <Skeleton className="h-10 w-full" label="Loading recent alerts" />
            <Skeleton className="h-10 w-full" />
            <Skeleton className="h-10 w-full" />
          </div>
        ) : recentAlertsQuery.isError ? (
          <ErrorState
            title="Unable to load recent alerts"
            message={parseApiError(recentAlertsQuery.error).message}
            onRetry={() => void recentAlertsQuery.refetch()}
          />
        ) : !recentAlertsQuery.data || recentAlertsQuery.data.content.length === 0 ? (
          <EmptyState
            title="No alerts yet"
            description="Suspicious and high-risk transactions will appear here."
          />
        ) : (
          <div className="overflow-x-auto rounded-base border border-border">
            <table className="w-full border-collapse text-left text-sm">
              <thead className="border-b border-border bg-background text-xs uppercase text-text-muted">
                <tr>
                  <th className="px-4 py-3 font-medium">Created</th>
                  <th className="px-4 py-3 font-medium">Severity</th>
                  <th className="px-4 py-3 font-medium">Customer</th>
                  <th className="px-4 py-3 font-medium">Risk</th>
                  <th className="px-4 py-3 font-medium">Status</th>
                  <th className="px-4 py-3 text-right font-medium">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-border bg-surface">
                {recentAlertsQuery.data.content.map((alert) => (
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
        )}
      </Card>
    </div>
  );
}
