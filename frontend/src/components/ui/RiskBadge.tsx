import { AlertTriangle, ShieldAlert, ShieldCheck } from 'lucide-react';
import { Badge } from './Badge';

export type RiskClassification = 'NORMAL' | 'SUSPICIOUS' | 'HIGH_RISK';

export interface RiskBadgeProps {
  classification: RiskClassification;
}

export function RiskBadge({ classification }: RiskBadgeProps) {
  switch (classification) {
    case 'NORMAL':
      return <Badge tone="normal" icon={<ShieldCheck className="h-3.5 w-3.5" />} label="Normal" />;
    case 'SUSPICIOUS':
      return (
        <Badge
          tone="suspicious"
          icon={<AlertTriangle className="h-3.5 w-3.5" />}
          label="Suspicious"
        />
      );
    case 'HIGH_RISK':
      return (
        <Badge tone="high-risk" icon={<ShieldAlert className="h-3.5 w-3.5" />} label="High-risk" />
      );
  }
}
