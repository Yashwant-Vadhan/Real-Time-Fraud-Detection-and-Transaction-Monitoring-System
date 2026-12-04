import { FlaskConical, Info, PlayCircle, Send, Zap } from 'lucide-react';
import { useState, type ReactNode } from 'react';
import { Card } from '../../../components/ui';
import { ManualTransactionPanel } from './ManualTransactionPanel';

export type SimulatorTab = 'manual' | 'auto' | 'scenarios';

interface TabDefinition {
  readonly id: SimulatorTab;
  readonly label: string;
  readonly icon: ReactNode;
}

const SIMULATOR_TABS: readonly TabDefinition[] = [
  { id: 'manual', label: 'Manual Transaction', icon: <Send className="h-4 w-4" /> },
  { id: 'auto', label: 'Automatic Simulation', icon: <PlayCircle className="h-4 w-4" /> },
  { id: 'scenarios', label: 'Fraud Scenarios', icon: <Zap className="h-4 w-4" /> },
];

export function SimulatorPage() {
  const [activeTab, setActiveTab] = useState<SimulatorTab>('manual');

  return (
    <div className="space-y-6">
      <header>
        <h1 className="text-xl font-semibold text-text">Transaction Simulator</h1>
        <p className="mt-1 text-sm text-text-muted">
          Generate synthetic UPI and card transactions to evaluate real-time fraud detection rules.
        </p>
      </header>

      {/* Permanent simulation notice visible across the entire simulator page (FR-CDB-04 / T5-012) */}
      <div
        role="status"
        aria-label="Simulation notice"
        className="flex items-start gap-3 rounded-base border border-info/40 bg-info-soft px-4 py-3 text-sm text-info"
      >
        <Info className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
        <div>
          <p className="font-semibold">Simulated transactions only.</p>
          <p className="text-xs opacity-90">
            All transactions created on this page are synthetic test entries. No real funds, bank
            accounts, or external payment networks are connected.
          </p>
        </div>
      </div>

      <div
        role="tablist"
        aria-label="Simulator modes"
        className="flex flex-wrap gap-2 border-b border-border pb-3"
      >
        {SIMULATOR_TABS.map((tab) => {
          const isSelected = activeTab === tab.id;
          return (
            <button
              key={tab.id}
              id={`simulator-tab-${tab.id}`}
              type="button"
              role="tab"
              aria-selected={isSelected}
              aria-controls={`simulator-panel-${tab.id}`}
              onClick={() => setActiveTab(tab.id)}
              className={`inline-flex items-center gap-2 rounded-base px-3.5 py-2 text-sm font-medium transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary ${
                isSelected
                  ? 'bg-primary text-white shadow-xs'
                  : 'border border-border bg-surface text-text-muted hover:bg-background hover:text-text'
              }`}
            >
              <span aria-hidden="true">{tab.icon}</span>
              {tab.label}
            </button>
          );
        })}
      </div>

      <div
        id={`simulator-panel-${activeTab}`}
        role="tabpanel"
        aria-labelledby={`simulator-tab-${activeTab}`}
      >
        {activeTab === 'manual' && <ManualTransactionPanel />}

        {activeTab === 'auto' && (
          <Card
            title="Automatic Simulation"
            description="Configure bounded batches of synthetic transactions at a chosen interval."
          >
            <div className="flex items-center gap-3 rounded-base border border-dashed border-border bg-background p-6 text-sm text-text-muted">
              <FlaskConical className="h-5 w-5 shrink-0 text-primary" aria-hidden="true" />
              <span>Automatic simulation controls will appear here once enabled.</span>
            </div>
          </Card>
        )}

        {activeTab === 'scenarios' && (
          <Card
            title="Fraud Scenarios"
            description="Run deterministic pre-built fraud scenarios to compare expected vs. triggered rules."
          >
            <div className="flex items-center gap-3 rounded-base border border-dashed border-border bg-background p-6 text-sm text-text-muted">
              <FlaskConical className="h-5 w-5 shrink-0 text-primary" aria-hidden="true" />
              <span>Fraud scenario presets will appear here once enabled.</span>
            </div>
          </Card>
        )}
      </div>
    </div>
  );
}
