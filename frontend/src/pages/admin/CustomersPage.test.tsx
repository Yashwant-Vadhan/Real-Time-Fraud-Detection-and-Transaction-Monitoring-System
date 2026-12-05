import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { adminCustomersApi } from '../../api';
import { ToastProvider } from '../../components/ui';
import type { AdminCustomerListItem, PageResponse } from '../../types';
import { CustomersPage } from './CustomersPage';

const CUSTOMERS_PAGE: PageResponse<AdminCustomerListItem> = {
  content: [
    {
      id: 'cust-1',
      name: 'Asha Ramesh',
      email: 'asha@example.com',
      registeredLocation: 'Chennai',
      enabled: true,
      createdAt: '2026-12-01T10:00:00Z',
      transactionCount: 5,
      alertCount: 1,
    },
    {
      id: 'cust-2',
      name: 'Vikram Nair',
      email: 'vikram@example.com',
      registeredLocation: 'Mumbai',
      enabled: false,
      createdAt: '2026-12-02T10:00:00Z',
      transactionCount: 2,
      alertCount: 0,
    },
  ],
  page: 0,
  size: 20,
  totalElements: 2,
  totalPages: 1,
};

function renderCustomersPage() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <MemoryRouter>
          <CustomersPage />
        </MemoryRouter>
      </ToastProvider>
    </QueryClientProvider>,
  );
}

describe('CustomersPage data table', () => {
  it('renders customer rows and applies search/status filters', async () => {
    const user = userEvent.setup();
    const listSpy = vi.spyOn(adminCustomersApi, 'list').mockResolvedValue(CUSTOMERS_PAGE);

    renderCustomersPage();

    expect(await screen.findByText('Asha Ramesh')).toBeInTheDocument();
    expect(screen.getByText('Vikram Nair')).toBeInTheDocument();

    await user.type(screen.getByLabelText(/Search name or email/i), 'asha');
    await user.selectOptions(screen.getByLabelText(/Account status/i), 'true');
    await user.click(screen.getByRole('button', { name: /Apply/i }));

    await waitFor(() => {
      expect(listSpy).toHaveBeenLastCalledWith(
        expect.objectContaining({ q: 'asha', enabled: true, page: 0 }),
      );
    });
  });

  it('renders empty state when no customers match filters', async () => {
    vi.spyOn(adminCustomersApi, 'list').mockResolvedValue({
      content: [],
      page: 0,
      size: 20,
      totalElements: 0,
      totalPages: 0,
    });

    renderCustomersPage();

    expect(await screen.findByText(/No customers/i)).toBeInTheDocument();
  });
});
