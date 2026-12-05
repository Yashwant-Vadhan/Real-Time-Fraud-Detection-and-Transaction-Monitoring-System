import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { customerApi } from '../../api';
import { ToastProvider } from '../../components/ui';
import type { PageResponse, TransactionResponse } from '../../types';
import { TransactionsPage } from './TransactionsPage';

const TX_PAGE: PageResponse<TransactionResponse> = {
  content: [
    {
      id: 'tx-1',
      customerId: 'cust-1',
      customerName: 'Asha R',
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
    },
  ],
  page: 0,
  size: 20,
  totalElements: 1,
  totalPages: 1,
};

function renderTransactionsPage() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <MemoryRouter>
          <TransactionsPage />
        </MemoryRouter>
      </ToastProvider>
    </QueryClientProvider>,
  );
}

describe('Customer TransactionsPage data table', () => {
  it('renders transactions table and filters by status', async () => {
    const user = userEvent.setup();
    const listSpy = vi.spyOn(customerApi, 'listTransactions').mockResolvedValue(TX_PAGE);

    renderTransactionsPage();

    expect(await screen.findByText('Jewel Palace')).toBeInTheDocument();
    expect(screen.getByText('Dubai')).toBeInTheDocument();

    await user.selectOptions(screen.getByLabelText(/^Status$/i), 'BLOCKED');

    await waitFor(() => {
      expect(listSpy).toHaveBeenLastCalledWith(
        expect.objectContaining({ status: 'BLOCKED', page: 0 }),
      );
    });
  });

  it('shows empty state when no transactions exist', async () => {
    vi.spyOn(customerApi, 'listTransactions').mockResolvedValue({
      content: [],
      page: 0,
      size: 20,
      totalElements: 0,
      totalPages: 0,
    });

    renderTransactionsPage();

    expect(await screen.findByText(/No transactions/i)).toBeInTheDocument();
  });
});
