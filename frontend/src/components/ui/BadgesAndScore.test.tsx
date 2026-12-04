import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import {
  InvestigationStatusBadge,
  RiskBadge,
  RiskScoreLabel,
  SeverityBadge,
  StatusBadge,
} from './index';

describe('Semantic badges and RiskScoreLabel', () => {
  it('renders RiskBadge with visible text and icon for every classification', () => {
    const { container } = render(
      <div>
        <RiskBadge classification="NORMAL" />
        <RiskBadge classification="SUSPICIOUS" />
        <RiskBadge classification="HIGH_RISK" />
      </div>,
    );

    expect(screen.getByText('Normal')).toBeInTheDocument();
    expect(screen.getByText('Suspicious')).toBeInTheDocument();
    expect(screen.getByText('High-risk')).toBeInTheDocument();
    expect(container.querySelectorAll('svg')).toHaveLength(3);
  });

  it('renders StatusBadge with visible text and icon for every transaction status', () => {
    const { container } = render(
      <div>
        <StatusBadge status="APPROVED" />
        <StatusBadge status="FLAGGED" />
        <StatusBadge status="BLOCKED" />
      </div>,
    );

    expect(screen.getByText('Approved')).toBeInTheDocument();
    expect(screen.getByText('Flagged')).toBeInTheDocument();
    expect(screen.getByText('Blocked')).toBeInTheDocument();
    expect(container.querySelectorAll('svg')).toHaveLength(3);
  });

  it('renders SeverityBadge and InvestigationStatusBadge with icons', () => {
    const { container } = render(
      <div>
        <SeverityBadge severity="STANDARD" />
        <SeverityBadge severity="URGENT" />
        <InvestigationStatusBadge status="UNDER_INVESTIGATION" />
        <InvestigationStatusBadge status="CONFIRMED_FRAUD" />
        <InvestigationStatusBadge status="FALSE_POSITIVE" />
      </div>,
    );

    expect(screen.getByText('Standard')).toBeInTheDocument();
    expect(screen.getByText('Urgent')).toBeInTheDocument();
    expect(screen.getByText('Open (under investigation)')).toBeInTheDocument();
    expect(screen.getByText('Confirmed Fraud')).toBeInTheDocument();
    expect(screen.getByText('False Positive')).toBeInTheDocument();
    expect(container.querySelectorAll('svg')).toHaveLength(5);
  });

  it('labels RiskScoreLabel as a rule-based indicator with the not-a-probability tooltip', () => {
    render(<RiskScoreLabel score={65} />);

    expect(screen.getByText('65/100')).toBeInTheDocument();
    expect(screen.getByText('Risk score (rule-based indicator)')).toBeInTheDocument();
    expect(screen.getByTitle('Not a probability of fraud')).toBeInTheDocument();
  });
});
