import { ShieldOff } from 'lucide-react';
import { Link } from 'react-router-dom';
import { Button } from '../components/ui';
import { useAuth } from '../hooks/useAuth';

export function ForbiddenPage() {
  const { user } = useAuth();
  const homePath = user ? (user.role === 'ADMIN' ? '/admin' : '/customer') : '/login';

  return (
    <main className="flex min-h-screen items-center justify-center bg-background p-6">
      <section className="w-full max-w-md rounded-card border border-border bg-surface p-8 text-center shadow-card">
        <div className="mx-auto mb-4 flex h-12 w-12 items-center justify-center rounded-full bg-high-risk-soft text-high-risk">
          <ShieldOff className="h-6 w-6" aria-hidden="true" />
        </div>
        <h1 className="text-xl font-semibold text-text">403 — Access Denied</h1>
        <p className="mt-2 text-sm text-text-muted">
          You do not have permission to view this page with your current account role.
        </p>
        <div className="mt-6">
          <Link to={homePath}>
            <Button variant="primary">Go to your dashboard</Button>
          </Link>
        </div>
      </section>
    </main>
  );
}
