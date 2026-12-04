import type { ReactNode } from 'react';

export type StatCardTone = 'default' | 'normal' | 'suspicious' | 'high-risk' | 'info';

export interface StatCardProps {
  label: string;
  value: string | number;
  helperText?: string;
  icon?: ReactNode;
  tone?: StatCardTone;
}

const ICON_TONE_CLASSES: Record<StatCardTone, string> = {
  default: 'bg-primary-soft text-primary',
  normal: 'bg-normal-soft text-normal',
  suspicious: 'bg-suspicious-soft text-suspicious',
  'high-risk': 'bg-high-risk-soft text-high-risk',
  info: 'bg-info-soft text-info',
};

export function StatCard({ label, value, helperText, icon, tone = 'default' }: StatCardProps) {
  return (
    <article className="rounded-card border border-border bg-surface p-5 shadow-card">
      <div className="flex items-start justify-between gap-3">
        <div>
          <p className="text-xs font-medium uppercase tracking-wide text-text-muted">{label}</p>
          <p className="tabular-money mt-2 text-2xl font-semibold text-text">{value}</p>
          {helperText && <p className="mt-1 text-xs text-text-muted">{helperText}</p>}
        </div>
        {icon && (
          <div
            className={['rounded-base p-2.5', ICON_TONE_CLASSES[tone]].join(' ')}
            aria-hidden="true"
          >
            {icon}
          </div>
        )}
      </div>
    </article>
  );
}
