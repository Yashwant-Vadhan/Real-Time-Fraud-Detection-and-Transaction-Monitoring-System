import { Bell, Siren } from 'lucide-react';
import { Badge } from './Badge';

export type AlertSeverity = 'STANDARD' | 'URGENT';

export interface SeverityBadgeProps {
  severity: AlertSeverity;
}

export function SeverityBadge({ severity }: SeverityBadgeProps) {
  if (severity === 'URGENT') {
    return <Badge tone="high-risk" icon={<Siren className="h-3.5 w-3.5" />} label="Urgent" />;
  }
  return <Badge tone="suspicious" icon={<Bell className="h-3.5 w-3.5" />} label="Standard" />;
}
