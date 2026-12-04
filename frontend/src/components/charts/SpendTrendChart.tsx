import {
  CartesianGrid,
  Legend,
  Line,
  LineChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { ChartFrame } from './ChartFrame';
import {
  formatChartDate,
  formatCompactInr,
  formatInr,
  usePrefersReducedMotion,
} from './chartFormat';

export interface SpendTrendPoint {
  date: string;
  count: number;
  amount: number;
}

export interface SpendTrendChartProps {
  data: SpendTrendPoint[];
  title?: string;
  description?: string;
  isLoading?: boolean;
  error?: string | null;
  onRetry?: () => void;
}

export function SpendTrendChart({
  data,
  title = '14-day spend & activity',
  description = 'Daily approved spend (INR) and transaction count',
  isLoading = false,
  error = null,
  onRetry,
}: SpendTrendChartProps) {
  const reducedMotion = usePrefersReducedMotion();
  const totalAmount = data.reduce((sum, d) => sum + d.amount, 0);
  const totalCount = data.reduce((sum, d) => sum + d.count, 0);
  const isEmpty = data.length === 0 || (totalAmount === 0 && totalCount === 0);

  const chartData = data.map((point) => ({
    ...point,
    label: formatChartDate(point.date),
  }));

  const summaryText = isEmpty
    ? 'No transaction activity in this period.'
    : `Total ${totalCount} transactions totalling ${formatInr(totalAmount)} across ${data.length} days.`;

  const tableContent = (
    <table className="w-full text-left text-sm">
      <thead className="border-b border-border bg-background text-xs uppercase text-text-muted">
        <tr>
          <th className="px-4 py-2 font-medium">Date</th>
          <th className="px-4 py-2 text-right font-medium">Transactions</th>
          <th className="px-4 py-2 text-right font-medium">Spend (INR)</th>
        </tr>
      </thead>
      <tbody className="divide-y divide-border">
        {chartData.map((row) => (
          <tr key={row.date}>
            <td className="px-4 py-2 text-text">{row.label}</td>
            <td className="px-4 py-2 text-right tabular-nums text-text">{row.count}</td>
            <td className="px-4 py-2 text-right tabular-nums text-text">{formatInr(row.amount)}</td>
          </tr>
        ))}
      </tbody>
    </table>
  );

  return (
    <ChartFrame
      title={title}
      description={description}
      isLoading={isLoading}
      error={error}
      onRetry={onRetry}
      isEmpty={isEmpty}
      emptyTitle="No recent spend activity"
      emptyDescription="Transactions from the last 14 days will appear here."
      summaryText={summaryText}
      tableContent={tableContent}
      chartHeightClass="h-72"
    >
      <ResponsiveContainer width="100%" height="100%">
        <LineChart data={chartData} margin={{ top: 8, right: 16, left: 4, bottom: 4 }}>
          <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
          <XAxis dataKey="label" tick={{ fill: '#475569', fontSize: 12 }} />
          <YAxis
            yAxisId="amount"
            tickFormatter={formatCompactInr}
            tick={{ fill: '#475569', fontSize: 12 }}
            width={64}
          />
          <YAxis
            yAxisId="count"
            orientation="right"
            allowDecimals={false}
            tick={{ fill: '#475569', fontSize: 12 }}
            width={40}
          />
          <Tooltip
            formatter={(value, name) => {
              const num = typeof value === 'number' ? value : Number(value ?? 0);
              const label = typeof name === 'string' ? name : 'Count';
              if (label === 'Spend (INR)') {
                return [formatInr(num), label];
              }
              return [num, label];
            }}
          />
          <Legend />
          <Line
            yAxisId="amount"
            type="monotone"
            dataKey="amount"
            name="Spend (INR)"
            stroke="#1d4ed8"
            strokeWidth={2}
            dot={{ r: 3, fill: '#1d4ed8' }}
            activeDot={{ r: 5 }}
            isAnimationActive={!reducedMotion}
          />
          <Line
            yAxisId="count"
            type="monotone"
            dataKey="count"
            name="Transactions"
            stroke="#0369a1"
            strokeWidth={2}
            strokeDasharray="5 5"
            dot={{ r: 3, fill: '#0369a1' }}
            activeDot={{ r: 5 }}
            isAnimationActive={!reducedMotion}
          />
        </LineChart>
      </ResponsiveContainer>
    </ChartFrame>
  );
}
