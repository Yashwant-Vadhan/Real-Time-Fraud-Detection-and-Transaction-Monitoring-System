import { AlertTriangle, CheckCircle2, Info, ShieldAlert } from 'lucide-react';
import { Cell, Pie, PieChart, ResponsiveContainer, Tooltip } from 'recharts';
import { ChartFrame } from './ChartFrame';
import { usePrefersReducedMotion } from './chartFormat';

export interface RiskDistributionItem {
  classification: string;
  count: number;
}

export interface RiskDistributionChartProps {
  data: RiskDistributionItem[];
  title?: string;
  description?: string;
  isLoading?: boolean;
  error?: string | null;
  onRetry?: () => void;
}

interface ClassificationMeta {
  label: string;
  color: string;
  textClass: string;
  Icon: typeof CheckCircle2;
}

const CLASSIFICATION_META: Record<string, ClassificationMeta> = {
  NORMAL: {
    label: 'Normal',
    color: '#15803d',
    textClass: 'text-normal',
    Icon: CheckCircle2,
  },
  SUSPICIOUS: {
    label: 'Suspicious',
    color: '#b45309',
    textClass: 'text-suspicious',
    Icon: AlertTriangle,
  },
  HIGH_RISK: {
    label: 'High-risk',
    color: '#b91c1c',
    textClass: 'text-high-risk',
    Icon: ShieldAlert,
  },
};

const DEFAULT_META: ClassificationMeta = {
  label: 'Other',
  color: '#0369a1',
  textClass: 'text-info',
  Icon: Info,
};

function getMeta(classification: string): ClassificationMeta {
  return CLASSIFICATION_META[classification] ?? { ...DEFAULT_META, label: classification };
}

export function RiskDistributionChart({
  data,
  title = 'Risk distribution',
  description = 'Breakdown of transactions by rule-based risk classification',
  isLoading = false,
  error = null,
  onRetry,
}: RiskDistributionChartProps) {
  const reducedMotion = usePrefersReducedMotion();
  const total = data.reduce((sum, item) => sum + item.count, 0);
  const isEmpty = data.length === 0 || total === 0;

  const enriched = data.map((item) => {
    const meta = getMeta(item.classification);
    const pct = total > 0 ? Math.round((item.count / total) * 100) : 0;
    return {
      ...item,
      label: meta.label,
      color: meta.color,
      textClass: meta.textClass,
      Icon: meta.Icon,
      pct,
    };
  });

  const summaryText = isEmpty
    ? 'No transactions recorded yet.'
    : `Total ${total} transactions: ${enriched.map((d) => `${d.label} ${d.count} (${d.pct}%)`).join(', ')}.`;

  const tableContent = (
    <table className="w-full text-left text-sm">
      <thead className="border-b border-border bg-background text-xs uppercase text-text-muted">
        <tr>
          <th className="px-4 py-2 font-medium">Classification</th>
          <th className="px-4 py-2 text-right font-medium">Count</th>
          <th className="px-4 py-2 text-right font-medium">Share</th>
        </tr>
      </thead>
      <tbody className="divide-y divide-border">
        {enriched.map((row) => (
          <tr key={row.classification}>
            <td className="px-4 py-2 font-medium text-text">
              <span className="inline-flex items-center gap-1.5">
                <row.Icon className={`h-4 w-4 ${row.textClass}`} aria-hidden="true" />
                {row.label}
              </span>
            </td>
            <td className="px-4 py-2 text-right tabular-nums text-text">{row.count}</td>
            <td className="px-4 py-2 text-right tabular-nums text-text-muted">{row.pct}%</td>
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
      emptyTitle="No risk distribution data"
      emptyDescription="Submit or simulate transactions to see classification totals."
      summaryText={summaryText}
      tableContent={tableContent}
      chartHeightClass="h-64"
    >
      <div className="flex h-full flex-col items-center gap-4 sm:flex-row">
        <div className="h-52 w-full sm:h-full sm:w-3/5">
          <ResponsiveContainer width="100%" height="100%">
            <PieChart>
              <Pie
                data={enriched}
                dataKey="count"
                nameKey="label"
                cx="50%"
                cy="50%"
                innerRadius={52}
                outerRadius={82}
                paddingAngle={2}
                isAnimationActive={!reducedMotion}
              >
                {enriched.map((entry) => (
                  <Cell
                    key={entry.classification}
                    fill={entry.color}
                    stroke="#ffffff"
                    strokeWidth={2}
                  />
                ))}
              </Pie>
              <Tooltip
                formatter={(value, name) => {
                  const num = typeof value === 'number' ? value : Number(value ?? 0);
                  const pct = total > 0 ? Math.round((num / total) * 100) : 0;
                  return [`${num} (${pct}%)`, typeof name === 'string' ? name : 'Count'];
                }}
              />
            </PieChart>
          </ResponsiveContainer>
        </div>
        <ul className="flex w-full flex-col gap-2 sm:w-2/5" aria-label="Risk distribution legend">
          {enriched.map((entry) => (
            <li
              key={entry.classification}
              className="flex items-center justify-between rounded-base border border-border bg-background px-3 py-2 text-sm"
            >
              <span className="inline-flex items-center gap-2 font-medium text-text">
                <entry.Icon className={`h-4 w-4 ${entry.textClass}`} aria-hidden="true" />
                {entry.label}
              </span>
              <span className="tabular-nums text-text-muted">
                {entry.count} ({entry.pct}%)
              </span>
            </li>
          ))}
        </ul>
      </div>
    </ChartFrame>
  );
}
