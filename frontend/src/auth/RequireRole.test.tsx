import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { AuthContext, type AuthContextValue } from './AuthContext';
import { RequireRole } from './RequireRole';
import type { CurrentUserResponse, UserRole } from '../types';

function buildAuthValue(overrides: Partial<AuthContextValue> = {}): AuthContextValue {
  return {
    user: null,
    isAuthenticated: false,
    isLoading: false,
    login: vi.fn(),
    logout: vi.fn(),
    refreshMe: vi.fn(),
    ...overrides,
  };
}

function renderWithRoleGuard(
  authValue: AuthContextValue,
  requiredRole: UserRole,
  initialPath: string,
) {
  return render(
    <AuthContext.Provider value={authValue}>
      <MemoryRouter initialEntries={[initialPath]}>
        <Routes>
          <Route path="/login" element={<div>Login Page</div>} />
          <Route path="/403" element={<div>Forbidden 403 Page</div>} />
          <Route element={<RequireRole role={requiredRole} />}>
            <Route path="/protected" element={<div>Protected Content</div>} />
          </Route>
        </Routes>
      </MemoryRouter>
    </AuthContext.Provider>,
  );
}

describe('RequireRole route guard', () => {
  it('shows a session loading indicator while auth state is loading', () => {
    renderWithRoleGuard(buildAuthValue({ isLoading: true }), 'CUSTOMER', '/protected');

    expect(screen.getByLabelText('Checking session')).toBeInTheDocument();
    expect(screen.queryByText('Protected Content')).not.toBeInTheDocument();
  });

  it('redirects unauthenticated visitors to /login', () => {
    renderWithRoleGuard(buildAuthValue({ isAuthenticated: false }), 'CUSTOMER', '/protected');

    expect(screen.getByText('Login Page')).toBeInTheDocument();
  });

  it('redirects a CUSTOMER visiting an ADMIN route to /403', () => {
    const customer: CurrentUserResponse = {
      id: 'u-1',
      name: 'Asha R',
      email: 'asha@example.com',
      role: 'CUSTOMER',
      customerId: 'c-1',
    };
    renderWithRoleGuard(
      buildAuthValue({ isAuthenticated: true, user: customer }),
      'ADMIN',
      '/protected',
    );

    expect(screen.getByText('Forbidden 403 Page')).toBeInTheDocument();
  });

  it('redirects an ADMIN visiting a CUSTOMER route to /403', () => {
    const admin: CurrentUserResponse = {
      id: 'a-1',
      name: 'Admin User',
      email: 'admin@example.com',
      role: 'ADMIN',
      customerId: null,
    };
    renderWithRoleGuard(
      buildAuthValue({ isAuthenticated: true, user: admin }),
      'CUSTOMER',
      '/protected',
    );

    expect(screen.getByText('Forbidden 403 Page')).toBeInTheDocument();
  });

  it('renders protected content when the authenticated role matches', () => {
    const customer: CurrentUserResponse = {
      id: 'u-2',
      name: 'Asha R',
      email: 'asha@example.com',
      role: 'CUSTOMER',
      customerId: 'c-2',
    };
    renderWithRoleGuard(
      buildAuthValue({ isAuthenticated: true, user: customer }),
      'CUSTOMER',
      '/protected',
    );

    expect(screen.getByText('Protected Content')).toBeInTheDocument();
  });
});
