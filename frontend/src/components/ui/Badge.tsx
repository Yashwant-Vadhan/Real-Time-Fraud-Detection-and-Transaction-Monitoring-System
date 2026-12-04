import type { ReactNode } from 'react';

export type BadgeTone = 'normal' | 'suspicious' | 'high-risk' | 'info' | 'neutral';

export interface BadgeProps {
  tone: BadgeTone;
  icon: ReactNode;
  label: string;
  className?: string;
}

const TONE_CLASSES: Record<BadgeTone, string> = {
  normal: 'bg-normal-soft text-normal',
  suspicious: 'bg-suspicious-soft text-suspicious',
  'high-risk': 'bg-high-risk-soft text-high-risk',
  info: 'bg-info-soft text-info',
  neutral: 'bg-background text-text-muted border border-border',
};

/**
 * Semantic badge that always renders both an icon and visible text (never color alone).
 */
export function Badge({ tone, icon, label, className = '' }: BadgeProps) {
  return (
    <span
      className={[
        'inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 text-xs font-medium',
        TONE_CLASSES[tone],
        className,
      ]
        .filter(Boolean)
        .join(' ')}
    >
      <span className="shrink-0" aria-hidden="true">
        {icon}
      </span>
      <span>{label}</span>
    </span>
  );
}
