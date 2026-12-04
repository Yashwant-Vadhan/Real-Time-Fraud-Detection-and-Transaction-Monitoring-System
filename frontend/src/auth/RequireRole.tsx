import { Navigate, Outlet, useLocation } from 'react-router-dom';
import { Skeleton } from '../components/ui';
import { useAuth } from '../hooks/useAuth';
import type { UserRole } from '../types';

export interface RequireRoleProps {
  role: UserRole;
}

/**
 * Route guard enforcing authentication and role match (DESIGN §11.2).
 * Unauthenticated users redirect to /login; role mismatch redirects to /403.
 */
export function RequireRole({ role }: RequireRoleProps) {
  const { user, isAuthenticated, isLoading } = useAuth();
  const location = useLocation();

  if (isLoading) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-background p-6">
        <div className="w-full max-w-md space-y-3">
          <Skeleton className="h-8 w-2/3" label="Checking session" />
          <Skeleton className="h-24 w-full" />
        </div>
      </div>
    );
  }

  if (!isAuthenticated || !user) {
    return <Navigate to="/login" state={{ from: location }} replace />;
  }

  if (user.role !== role) {
    return <Navigate to="/403" replace />;
  }

  return <Outlet />;
}
