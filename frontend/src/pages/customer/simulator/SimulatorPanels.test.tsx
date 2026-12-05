import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { authApi, customerApi, simulatorApi } from '../../../api';
import { ToastProvider } from '../../../components/ui';
import type {
  AutoSimulationStatusResponse,
  CustomerProfileResponse,
  CustomerTransactionDetailResponse,
  FraudScenarioCatalogItem,
  ScenarioRunResponse,
  SimulatorLimitsResponse,
} from '../../../types';
import { AutoSimulationPanel } from './AutoSimulationPanel';
import { FraudScenarioPanel } from './FraudScenarioPanel';
import { ManualTransactionPanel } from './ManualTransactionPanel';

function withProviders(ui: React.ReactNode) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <MemoryRouter>{ui}</MemoryRouter>
      </ToastProvider>
    </QueryClientProvider>,
  );
}

const PROFILE: CustomerProfileResponse = {
  customerId: 'cust-1',
  name: 'Asha R',
  email: 'asha@example.com',
  registeredLocation: 'Chennai',
  memberSince: '2026-12-01T00:00:00Z',
};

const LIMITS: SimulatorLimitsResponse = {
  maxAutoCount: 50,
  minIntervalSeconds: 1,
  maxIntervalSeconds: 10,
  defaultCount: 10,
  defaultIntervalSeconds: 2,
  maxScenarioTransactions: 10,
  simulatedCap: 500,
  simulatedUsed: 10,
};

describe('Simulator panels', () => {
  it('ManualTransactionPanel submits a manual transaction and displays outcome banner', async () => {
    const user = userEvent.setup();
    vi.spyOn(authApi, 'getLocations').mockResolvedValue(['Chennai', 'Mumbai', 'Dubai']);
    vi.spyOn(customerApi, 'getProfile').mockResolvedValue(PROFILE);

    const detail: CustomerTransactionDetailResponse = {
      id: 'tx-100',
      customerId: 'cust-1',
      customerName: 'Asha R',
      amount: 65000,
      currency: 'INR',
      merchantName: 'Metro Mart',
      transactionType: 'CARD',
      location: 'Dubai',
      transactionTimestamp: '2026-12-05T10:00:00Z',
      status: 'FLAGGED',
      riskScore: 45,
      riskClassification: 'SUSPICIOUS',
      source: 'MANUAL',
      alertId: 'alert-100',
      riskAssessment: {
        riskScore: 45,
        classification: 'SUSPICIOUS',
        triggeredRules: [],
        assessedAt: '2026-12-05T10:00:00Z',
      },
    };
    const createSpy = vi.spyOn(customerApi, 'createManualTransaction').mockResolvedValue(detail);

    withProviders(<ManualTransactionPanel />);

    await user.type(await screen.findByLabelText(/Amount \(INR\)/i), '65000');
    await user.type(screen.getByLabelText(/Merchant/i), 'Metro Mart');
    await user.selectOptions(screen.getByLabelText(/Transaction type/i), 'CARD');
    await user.selectOptions(screen.getByLabelText(/Location/i), 'Dubai');
    await user.click(screen.getByRole('button', { name: /Submit simulated transaction/i }));

    await waitFor(() => {
      expect(createSpy).toHaveBeenCalledWith({
        amount: 65000,
        merchantName: 'Metro Mart',
        transactionType: 'CARD',
        location: 'Dubai',
      });
    });
    expect(await screen.findByText('Transaction flagged for review')).toBeInTheDocument();
  });

  it('AutoSimulationPanel starts automatic simulation and displays RUNNING state', async () => {
    const user = userEvent.setup();
    vi.spyOn(simulatorApi, 'getLimits').mockResolvedValue(LIMITS);
    vi.spyOn(simulatorApi, 'getAutoSimulationStatus').mockResolvedValue({
      state: 'IDLE',
      requested: 0,
      generated: 0,
      intervalSeconds: 2,
      startedAt: null,
      finishedAt: null,
      lastError: null,
    } satisfies AutoSimulationStatusResponse);
    const startSpy = vi.spyOn(simulatorApi, 'startAutoSimulation').mockResolvedValue({
      state: 'RUNNING',
      requested: 10,
      generated: 1,
      intervalSeconds: 2,
      startedAt: '2026-12-05T10:00:00Z',
      finishedAt: null,
      lastError: null,
    });

    withProviders(<AutoSimulationPanel />);

    const startBtn = await screen.findByRole('button', { name: /Start simulation/i });
    await user.click(startBtn);

    await waitFor(() => {
      expect(startSpy).toHaveBeenCalled();
      expect(startSpy.mock.calls[0]?.[0]).toEqual({ count: 10, intervalSeconds: 2 });
    });
    expect(
      await screen.findByText(/Automatic simulation started \(10 transactions\)/i),
    ).toBeInTheDocument();
  });

  it('FraudScenarioPanel lists scenarios and runs a selected scenario', async () => {
    const user = userEvent.setup();
    const scenarios: FraudScenarioCatalogItem[] = [
      {
        code: 'HIGH_VALUE_SPIKE',
        name: 'High-Value Spike',
        description: 'Submits a transaction exceeding the high-value threshold.',
        expectedRules: ['HIGH_VALUE'],
      },
    ];
    vi.spyOn(simulatorApi, 'listScenarios').mockResolvedValue(scenarios);
    const runSpy = vi.spyOn(simulatorApi, 'runScenario').mockResolvedValue({
      scenarioCode: 'HIGH_VALUE_SPIKE',
      expectedRules: ['HIGH_VALUE'],
      triggeredRules: ['HIGH_VALUE'],
      expectedRulesTriggered: true,
      notes: 'Triggered HIGH_VALUE rule.',
      transactions: [
        {
          id: 'tx-200',
          customerId: 'cust-1',
          customerName: 'Asha R',
          amount: 95000,
          currency: 'INR',
          merchantName: 'Luxury Store',
          transactionType: 'CARD',
          location: 'Chennai',
          transactionTimestamp: '2026-12-05T10:05:00Z',
          status: 'BLOCKED',
          riskScore: 70,
          riskClassification: 'HIGH_RISK',
          source: 'FRAUD_SCENARIO',
        },
      ],
    } satisfies ScenarioRunResponse);

    withProviders(<FraudScenarioPanel />);

    expect(await screen.findByText('High-Value Spike')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /Run scenario/i }));

    await waitFor(() => {
      expect(runSpy).toHaveBeenCalledWith('HIGH_VALUE_SPIKE');
    });
    expect(await screen.findByText(/Scenario HIGH_VALUE_SPIKE completed/i)).toBeInTheDocument();
  });
});
