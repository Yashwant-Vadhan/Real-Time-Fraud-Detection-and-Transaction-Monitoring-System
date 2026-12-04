import { CheckCircle2, Clock, ShieldX } from 'lucide-react';
import { Badge } from './Badge';

export type InvestigationStatus = 'UNDER_INVESTIGATION' | 'CONFIRMED_FRAUD' | 'FALSE_POSITIVE';

export interface InvestigationStatusBadgeProps {
  status: InvestigationStatus;
}

/**
 * Displays alert/case investigation status with icon + text.
 * Uses "Open (under investigation)" for UNDER_INVESTIGATION per CD-009.
 */
export function InvestigationStatusBadge({ status }: InvestigationStatusBadgeProps) {
  switch (status) {
    case 'UNDER_INVESTIGATION':
      return (
        <Badge
          tone="info"
          icon={<Clock className="h-3.5 w-3.5" />}
          label="Open (under investigation)"
        />
      );
    case 'CONFIRMED_FRAUD':
      return (
        <Badge
          tone="high-risk"
          icon={<ShieldX className="h-3.5 w-3.5" />}
          label="Confirmed Fraud"
        />
      );
    case 'FALSE_POSITIVE':
      return (
        <Badge
          tone="normal"
          icon={<CheckCircle2 className="h-3.5 w-3.5" />}
          label="False Positive"
        />
      );
  }
}
