import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { ApiError } from '../../api';
import { AuthContext, type AuthContextValue } from '../../auth';
import { ToastProvider } from '../../components/ui';
import type { CurrentUserResponse } from '../../types';
import { LoginPage } from './LoginPage';

function renderLogin(loginMock: AuthContextValue['login']) {
  const authValue: AuthContextValue = {
    user: null,
    isAuthenticated: false,
    isLoading: false,
    login: loginMock,
    logout: vi.fn(),
    refreshMe: vi.fn(),
  };

  return render(
    <ToastProvider>
      <AuthContext.Provider value={authValue}>
        <MemoryRouter initialEntries={['/login']}>
          <Routes>
            <Route path="/login" element={<LoginPage />} />
            <Route path="/customer" element={<div>Customer Dashboard</div>} />
            <Route path="/admin" element={<div>Admin Dashboard</div>} />
          </Routes>
        </MemoryRouter>
      </AuthContext.Provider>
    </ToastProvider>,
  );
}

describe('LoginPage form', () => {
  it('validates required email and password client-side without calling login', async () => {
    const user = userEvent.setup();
    const loginMock = vi.fn();
    renderLogin(loginMock);

    await user.click(screen.getByRole('button', { name: /Sign in/i }));

    expect(screen.getByText('Email is required.')).toBeInTheDocument();
    expect(screen.getByText('Password is required.')).toBeInTheDocument();
    expect(loginMock).not.toHaveBeenCalled();
  });

  it('submits valid customer credentials and navigates to /customer', async () => {
    const user = userEvent.setup();
    const customer: CurrentUserResponse = {
      id: 'u-1',
      name: 'Asha R',
      email: 'asha@example.com',
      role: 'CUSTOMER',
      customerId: 'c-1',
    };
    const loginMock = vi.fn().mockResolvedValue(customer);
    renderLogin(loginMock);

    await user.type(screen.getByLabelText(/Email address/i), 'asha@example.com');
    await user.type(screen.getByLabelText(/Password/i), 'Secret123!');
    await user.click(screen.getByRole('button', { name: /Sign in/i }));

    await waitFor(() => {
      expect(screen.getByText('Customer Dashboard')).toBeInTheDocument();
    });
    expect(loginMock).toHaveBeenCalledWith({
      email: 'asha@example.com',
      password: 'Secret123!',
    });
  });

  it('submits valid admin credentials and navigates to /admin', async () => {
    const user = userEvent.setup();
    const admin: CurrentUserResponse = {
      id: 'a-1',
      name: 'System Admin',
      email: 'admin@example.com',
      role: 'ADMIN',
      customerId: null,
    };
    const loginMock = vi.fn().mockResolvedValue(admin);
    renderLogin(loginMock);

    await user.type(screen.getByLabelText(/Email address/i), 'admin@example.com');
    await user.type(screen.getByLabelText(/Password/i), 'AdminPass123!');
    await user.click(screen.getByRole('button', { name: /Sign in/i }));

    await waitFor(() => {
      expect(screen.getByText('Admin Dashboard')).toBeInTheDocument();
    });
  });

  it('displays inline server error banner when authentication fails', async () => {
    const user = userEvent.setup();
    const loginMock = vi.fn().mockRejectedValue(
      new ApiError({
        type: 'about:blank',
        title: 'Unauthorized',
        status: 401,
        code: 'INVALID_CREDENTIALS',
        detail: 'Invalid email or password.',
        instance: '/api/v1/auth/login',
        timestamp: '2026-12-04T12:00:00Z',
        requestId: 'req-1',
        errors: [],
      }),
    );
    renderLogin(loginMock);

    await user.type(screen.getByLabelText(/Email address/i), 'asha@example.com');
    await user.type(screen.getByLabelText(/Password/i), 'WrongPass123');
    await user.click(screen.getByRole('button', { name: /Sign in/i }));

    const alerts = await screen.findAllByText('Invalid email or password.');
    expect(alerts.length).toBeGreaterThanOrEqual(1);
    expect(screen.getByRole('alert')).toHaveTextContent('Invalid email or password.');
  });
});
