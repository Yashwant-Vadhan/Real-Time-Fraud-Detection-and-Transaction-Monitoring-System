import type { ReactNode } from 'react';
import {
  Bar,
  BarChart,
  CartesianGrid,
  Legend,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { ChartFrame } from './ChartFrame';
import { formatChartDate, usePrefersReducedMotion } from './chartFormat';

export interface ActivityTrendPoint {
  date: string;
  total: number;
  normal: number;
  suspicious: number;
  highRisk: number;
}

export interface ActivityTrendChartProps {
  data: ActivityTrendPoint[];
  title?: string;
  description?: string;
  action?: ReactNode;
  isLoading?: boolean;
  error?: string | null;
  onRetry?: () => void;
}

export function ActivityTrendChart({
  data,
  title = 'Activity trend',
  description = 'Daily transaction volume stacked by risk classification',
  action,
  isLoading = false,
  error = null,
  onRetry,
}: ActivityTrendChartProps) {
  const reducedMotion = usePrefersReducedMotion();
  const totals = data.reduce(
    (acc, d) => ({
      total: acc.total + d.total,
      normal: acc.normal + d.normal,
      suspicious: acc.suspicious + d.suspicious,
      highRisk: acc.highRisk + d.highRisk,
    }),
    { total: 0, normal: 0, suspicious: 0, highRisk: 0 },
  );
  const isEmpty = data.length === 0 || totals.total === 0;

  const chartData = data.map((point) => ({
    ...point,
    label: formatChartDate(point.date),
  }));

  const summaryText = isEmpty
    ? 'No transactions recorded in the selected window.'
    : `Total ${totals.total} transactions (${totals.normal} Normal, ${totals.suspicious} Suspicious, ${totals.highRisk} High-risk) across ${data.length} days.`;

  const tableContent = (
    <table className="w-full text-left text-sm">
      <thead className="border-b border-border bg-background text-xs uppercase text-text-muted">
        <tr>
          <th className="px-4 py-2 font-medium">Date</th>
          <th className="px-4 py-2 text-right font-medium">Normal</th>
          <th className="px-4 py-2 text-right font-medium">Suspicious</th>
          <th className="px-4 py-2 text-right font-medium">High-risk</th>
          <th className="px-4 py-2 text-right font-medium">Total</th>
        </tr>
      </thead>
      <tbody className="divide-y divide-border">
        {chartData.map((row) => (
          <tr key={row.date}>
            <td className="px-4 py-2 text-text">{row.label}</td>
            <td className="px-4 py-2 text-right tabular-nums text-normal">{row.normal}</td>
            <td className="px-4 py-2 text-right tabular-nums text-suspicious">{row.suspicious}</td>
            <td className="px-4 py-2 text-right tabular-nums text-high-risk">{row.highRisk}</td>
            <td className="px-4 py-2 text-right font-medium tabular-nums text-text">{row.total}</td>
          </tr>
        ))}
      </tbody>
    </table>
  );

  return (
    <ChartFrame
      title={title}
      description={description}
      action={action}
      isLoading={isLoading}
      error={error}
      onRetry={onRetry}
      isEmpty={isEmpty}
      emptyTitle="No activity trend data"
      emptyDescription="Daily stacked transaction counts will appear once transactions are processed."
      summaryText={summaryText}
      tableContent={tableContent}
      chartHeightClass="h-72"
    >
      <ResponsiveContainer width="100%" height="100%">
        <BarChart data={chartData} margin={{ top: 8, right: 12, left: 0, bottom: 4 }}>
          <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
          <XAxis dataKey="label" tick={{ fill: '#475569', fontSize: 12 }} />
          <YAxis allowDecimals={false} tick={{ fill: '#475569', fontSize: 12 }} width={44} />
          <Tooltip />
          <Legend />
          <Bar
            dataKey="normal"
            name="Normal"
            stackId="activity"
            fill="#15803d"
            isAnimationActive={!reducedMotion}
          />
          <Bar
            dataKey="suspicious"
            name="Suspicious"
            stackId="activity"
            fill="#b45309"
            isAnimationActive={!reducedMotion}
          />
          <Bar
            dataKey="highRisk"
            name="High-risk"
            stackId="activity"
            fill="#b91c1c"
            radius={[4, 4, 0, 0]}
            isAnimationActive={!reducedMotion}
          />
        </BarChart>
      </ResponsiveContainer>
    </ChartFrame>
  );
}
