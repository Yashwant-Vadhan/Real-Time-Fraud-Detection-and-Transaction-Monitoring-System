import { Ban, CheckCircle2, Flag } from 'lucide-react';
import { Badge } from './Badge';

export type TransactionStatus = 'APPROVED' | 'FLAGGED' | 'BLOCKED';

export interface StatusBadgeProps {
  status: TransactionStatus;
}

export function StatusBadge({ status }: StatusBadgeProps) {
  switch (status) {
    case 'APPROVED':
      return (
        <Badge tone="normal" icon={<CheckCircle2 className="h-3.5 w-3.5" />} label="Approved" />
      );
    case 'FLAGGED':
      return <Badge tone="suspicious" icon={<Flag className="h-3.5 w-3.5" />} label="Flagged" />;
    case 'BLOCKED':
      return <Badge tone="high-risk" icon={<Ban className="h-3.5 w-3.5" />} label="Blocked" />;
  }
}
