import { Info } from 'lucide-react';

export interface RiskScoreLabelProps {
  score: number;
  showCaption?: boolean;
}

/**
 * Renders the risk score strictly following FR-RSK-05 wording:
 * always labelled "Risk score (rule-based indicator)" with tooltip "Not a probability of fraud".
 */
export function RiskScoreLabel({ score, showCaption = true }: RiskScoreLabelProps) {
  return (
    <span className="inline-flex items-center gap-1.5">
      <span className="tabular-money font-semibold text-text">{score}/100</span>
      {showCaption && (
        <span className="text-xs text-text-muted">Risk score (rule-based indicator)</span>
      )}
      <span
        tabIndex={0}
        title="Not a probability of fraud"
        aria-label="Risk score (rule-based indicator). Not a probability of fraud."
        className="inline-flex cursor-help items-center text-text-muted hover:text-text"
      >
        <Info className="h-3.5 w-3.5" aria-hidden="true" />
      </span>
    </span>
  );
}
