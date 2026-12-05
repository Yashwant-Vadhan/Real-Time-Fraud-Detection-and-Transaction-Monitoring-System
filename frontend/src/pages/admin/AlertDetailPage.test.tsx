import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { adminAlertsApi, adminCustomersApi } from '../../api';
import { ToastProvider } from '../../components/ui';
import type { AdminAlertDetailResponse, InvestigationNoteView } from '../../types';
import { AlertDetailPage } from './AlertDetailPage';

const ALERT_DETAIL: AdminAlertDetailResponse = {
  alert: {
    id: 'alert-1',
    transactionId: 'tx-1',
    customerId: 'cust-1',
    customerName: 'Asha Ramesh',
    riskScore: 65,
    riskClassification: 'HIGH_RISK',
    severity: 'URGENT',
    investigationStatus: 'UNDER_INVESTIGATION',
    createdAt: '2026-12-04T09:15:30Z',
  },
  transaction: {
    id: 'tx-1',
    customerId: 'cust-1',
    customerName: 'Asha Ramesh',
    amount: 75000,
    currency: 'INR',
    merchantName: 'Jewel Palace',
    transactionType: 'CARD',
    location: 'Dubai',
    transactionTimestamp: '2026-12-04T09:15:30Z',
    status: 'BLOCKED',
    riskScore: 65,
    riskClassification: 'HIGH_RISK',
    source: 'MANUAL',
    alertId: 'alert-1',
    riskAssessment: {
      riskScore: 65,
      rawScore: 65,
      classification: 'HIGH_RISK',
      explanation: 'High-value transaction in unusual location.',
      triggeredRules: [
        {
          ruleCode: 'HIGH_VALUE',
          ruleName: 'High-value transaction',
          weight: 30,
          contribution: 30,
          reason: 'Amount exceeds 50000 INR.',
          customerSummary: 'High amount.',
          evidence: {},
        },
      ],
      assessedAt: '2026-12-04T09:15:30Z',
      configSnapshot: {
        rules: {},
        thresholds: { suspiciousMin: 30, highRiskMin: 60 },
      },
    },
  },
  customer: {
    id: 'cust-1',
    name: 'Asha Ramesh',
    email: 'asha@example.com',
    registeredLocation: 'Chennai',
    totalTransactions: 1,
  },
  notes: [],
  statusHistory: [],
  case: null,
};

function renderAlertDetail() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <MemoryRouter initialEntries={['/admin/alerts/alert-1']}>
          <Routes>
            <Route path="/admin/alerts/:alertId" element={<AlertDetailPage />} />
          </Routes>
        </MemoryRouter>
      </ToastProvider>
    </QueryClientProvider>,
  );
}

describe('AlertDetailPage investigation form', () => {
  it('adds an investigation note and updates alert status with confirmation modal', async () => {
    const user = userEvent.setup();
    vi.spyOn(adminAlertsApi, 'getAlert').mockResolvedValue(ALERT_DETAIL);
    vi.spyOn(adminCustomersApi, 'listTransactions').mockResolvedValue({
      content: [],
      page: 0,
      size: 10,
      totalElements: 0,
      totalPages: 0,
    });

    const noteResp: InvestigationNoteView = {
      id: 'note-1',
      author: { id: 'admin-1', name: 'Admin' },
      note: 'Verified with customer; unrecognized foreign card charge.',
      createdAt: '2026-12-05T10:00:00Z',
    };
    const addNoteSpy = vi.spyOn(adminAlertsApi, 'addNote').mockResolvedValue(noteResp);

    const updatedAlert: AdminAlertDetailResponse = {
      ...ALERT_DETAIL,
      alert: { ...ALERT_DETAIL.alert, investigationStatus: 'CONFIRMED_FRAUD' },
      notes: [noteResp],
    };
    const changeStatusSpy = vi.spyOn(adminAlertsApi, 'changeStatus').mockResolvedValue(updatedAlert);

    renderAlertDetail();

    expect(await screen.findByText('Jewel Palace')).toBeInTheDocument();

    // Add investigation note
    await user.type(
      screen.getByLabelText(/Add Investigation Note/i),
      'Verified with customer; unrecognized foreign card charge.',
    );
    await user.click(screen.getByRole('button', { name: /Add note/i }));

    await waitFor(() => {
      expect(addNoteSpy).toHaveBeenCalledWith('alert-1', {
        note: 'Verified with customer; unrecognized foreign card charge.',
      });
    });
    expect(await screen.findByText('Investigation note added.')).toBeInTheDocument();

    // Update investigation status with findings + confirm modal
    await user.type(
      screen.getByPlaceholderText(/Document final investigation findings/i),
      'Confirmed fraudulent card transaction from unrecognized location.',
    );
    await user.click(screen.getByRole('button', { name: /Confirm Fraud/i }));

    expect(screen.getByRole('dialog')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /Confirm Transition/i }));

    await waitFor(() => {
      expect(changeStatusSpy).toHaveBeenCalledWith('alert-1', {
        status: 'CONFIRMED_FRAUD',
        findings: 'Confirmed fraudulent card transaction from unrecognized location.',
      });
    });
    expect(
      await screen.findByText('Alert status updated to CONFIRMED_FRAUD.'),
    ).toBeInTheDocument();
  });
});
