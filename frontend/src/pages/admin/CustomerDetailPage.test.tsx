import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { ApiError, adminCustomersApi } from '../../api';
import { ToastProvider } from '../../components/ui';
import type { AdminCustomerDetailResponse, AdminCustomerListItem } from '../../types';
import { CustomerDetailPage } from './CustomerDetailPage';

const CUSTOMER_DETAIL: AdminCustomerDetailResponse = {
  id: 'cust-1',
  name: 'Asha Ramesh',
  email: 'asha@example.com',
  registeredLocation: 'Chennai',
  enabled: true,
  createdAt: '2026-12-01T10:00:00Z',
  transactionCount: 3,
  alertCount: 1,
  lastLoginAt: '2026-12-04T12:00:00Z',
  stats: {
    byClassification: { normal: 2, suspicious: 1, highRisk: 0 },
    byStatus: { approved: 2, flagged: 1, blocked: 0 },
    totalApprovedAmount: 1500,
  },
};

function renderPage() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <MemoryRouter initialEntries={['/admin/customers/cust-1']}>
          <Routes>
            <Route path="/admin/customers/:customerId" element={<CustomerDetailPage />} />
          </Routes>
        </MemoryRouter>
      </ToastProvider>
    </QueryClientProvider>,
  );
}

describe('CustomerDetailPage enable/disable control', () => {
  it('asks for confirmation, disables account, shows toast, and refreshes status', async () => {
    const user = userEvent.setup();
    let currentEnabled = true;

    vi.spyOn(adminCustomersApi, 'getById').mockImplementation(async () => ({
      ...CUSTOMER_DETAIL,
      enabled: currentEnabled,
    }));
    vi.spyOn(adminCustomersApi, 'listTransactions').mockResolvedValue({
      content: [],
      page: 0,
      size: 20,
      totalElements: 0,
      totalPages: 0,
    });
    const updateSpy = vi
      .spyOn(adminCustomersApi, 'updateStatus')
      .mockImplementation(async (_id, req) => {
        currentEnabled = req.enabled;
        return {
          id: CUSTOMER_DETAIL.id,
          name: CUSTOMER_DETAIL.name,
          email: CUSTOMER_DETAIL.email,
          registeredLocation: CUSTOMER_DETAIL.registeredLocation,
          enabled: currentEnabled,
          createdAt: CUSTOMER_DETAIL.createdAt,
          transactionCount: CUSTOMER_DETAIL.transactionCount,
          alertCount: CUSTOMER_DETAIL.alertCount,
        } satisfies AdminCustomerListItem;
      });

    renderPage();

    const disableBtn = await screen.findByRole('button', { name: /Disable account/i });
    await user.click(disableBtn);

    expect(screen.getByRole('dialog')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /^Disable$/i }));

    await waitFor(() => {
      expect(updateSpy).toHaveBeenCalledWith('cust-1', { enabled: false });
    });
    expect(await screen.findByText('Customer account disabled.')).toBeInTheDocument();
    expect(await screen.findByRole('button', { name: /Enable account/i })).toBeInTheDocument();
  });

  it('shows error toast when status update fails', async () => {
    const user = userEvent.setup();

    vi.spyOn(adminCustomersApi, 'getById').mockResolvedValue(CUSTOMER_DETAIL);
    vi.spyOn(adminCustomersApi, 'listTransactions').mockResolvedValue({
      content: [],
      page: 0,
      size: 20,
      totalElements: 0,
      totalPages: 0,
    });
    vi.spyOn(adminCustomersApi, 'updateStatus').mockRejectedValue(
      new ApiError({
        type: 'about:blank',
        title: 'Internal Error',
        status: 500,
        code: 'INTERNAL_ERROR',
        detail: 'Failed to update customer status.',
        instance: '/api/v1/admin/customers/cust-1/status',
        timestamp: '2026-12-05T00:00:00Z',
        requestId: 'req-1',
        errors: [],
      }),
    );

    renderPage();

    await user.click(await screen.findByRole('button', { name: /Disable account/i }));
    await user.click(screen.getByRole('button', { name: /^Disable$/i }));

    expect(await screen.findByText('Failed to update customer status.')).toBeInTheDocument();
  });
});
