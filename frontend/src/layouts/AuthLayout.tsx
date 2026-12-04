import { ShieldAlert } from 'lucide-react';
import { Navigate, Outlet } from 'react-router-dom';
import { useAuth } from '../hooks/useAuth';

/**
 * Centered authentication layout for /login and /register (DESIGN §11.2, §11.4).
 * Redirects already-authenticated users to their role home.
 */
export function AuthLayout() {
  const { user, isAuthenticated, isLoading } = useAuth();

  if (!isLoading && isAuthenticated && user) {
    return <Navigate to={user.role === 'ADMIN' ? '/admin' : '/customer'} replace />;
  }

  return (
    <div className="flex min-h-screen flex-col items-center justify-center bg-background px-4 py-8">
      <div className="mb-6 flex flex-col items-center text-center">
        <div className="mb-3 flex h-12 w-12 items-center justify-center rounded-card bg-primary-soft text-primary">
          <ShieldAlert className="h-6 w-6" aria-hidden="true" />
        </div>
        <h1 className="text-xl font-semibold text-text">Fraud Detection &amp; Monitoring</h1>
        <p className="mt-1 max-w-sm text-xs text-text-muted">
          Simulated transaction monitoring prototype. Rule-based risk scoring indicator — not a
          probability of fraud.
        </p>
      </div>
      <main className="w-full max-w-md rounded-card border border-border bg-surface p-6 shadow-card">
        <Outlet />
      </main>
    </div>
  );
}
