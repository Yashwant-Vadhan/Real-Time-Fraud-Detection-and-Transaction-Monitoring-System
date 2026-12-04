import { Navigate, Route, Routes } from 'react-router-dom';
import { RequireRole } from './auth';
import { Skeleton } from './components/ui';
import { useAuth } from './hooks/useAuth';
import { AdminLayout, AuthLayout, CustomerLayout } from './layouts';
import { ForbiddenPage } from './pages/ForbiddenPage';
import { NotFoundPage } from './pages/NotFoundPage';
import { PlaceholderPage } from './pages/PlaceholderPage';

function RootRedirect() {
  const { user, isAuthenticated, isLoading } = useAuth();
  if (isLoading) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-background p-6">
        <Skeleton className="h-10 w-48" label="Loading application" />
      </div>
    );
  }
  if (!isAuthenticated || !user) {
    return <Navigate to="/login" replace />;
  }
  return <Navigate to={user.role === 'ADMIN' ? '/admin' : '/customer'} replace />;
}

export function App() {
  return (
    <Routes>
      <Route path="/" element={<RootRedirect />} />

      {/* Public auth routes (DESIGN §11.2) */}
      <Route element={<AuthLayout />}>
        <Route
          path="/login"
          element={
            <PlaceholderPage title="Sign in" description="Login screen (implemented in T5-006)." />
          }
        />
        <Route
          path="/register"
          element={
            <PlaceholderPage
              title="Create account"
              description="Customer registration screen (implemented in T5-006)."
            />
          }
        />
      </Route>

      {/* Customer routes (ROLE_CUSTOMER) */}
      <Route element={<RequireRole role="CUSTOMER" />}>
        <Route path="/customer" element={<CustomerLayout />}>
          <Route
            index
            element={
              <PlaceholderPage
                title="Personal Overview"
                description="Customer statistics and recent transactions."
              />
            }
          />
          <Route
            path="transactions"
            element={
              <PlaceholderPage
                title="My Transactions"
                description="Transaction history with risk explanations."
              />
            }
          />
          <Route
            path="alerts"
            element={
              <PlaceholderPage
                title="My Alerts"
                description="Alerts raised on your simulated transactions."
              />
            }
          />
          <Route
            path="simulator"
            element={
              <PlaceholderPage
                title="Transaction Simulator"
                description="Manual, automatic, and fraud-scenario simulation."
              />
            }
          />
          <Route
            path="profile"
            element={
              <PlaceholderPage
                title="My Profile"
                description="Read-only customer profile details."
              />
            }
          />
        </Route>
      </Route>

      {/* Admin routes (ROLE_ADMIN) */}
      <Route element={<RequireRole role="ADMIN" />}>
        <Route path="/admin" element={<AdminLayout />}>
          <Route
            index
            element={
              <PlaceholderPage
                title="Overview"
                description="System-wide transaction and alert analytics."
              />
            }
          />
          <Route
            path="transactions"
            element={
              <PlaceholderPage
                title="Transactions"
                description="Search and inspect all customer transactions."
              />
            }
          />
          <Route
            path="alerts"
            element={
              <PlaceholderPage
                title="Fraud Alerts"
                description="Review and investigate flagged and blocked alerts."
              />
            }
          />
          <Route
            path="alerts/:alertId"
            element={
              <PlaceholderPage
                title="Alert Investigation"
                description="Detailed investigation workflow for the selected alert."
              />
            }
          />
          <Route
            path="customers"
            element={
              <PlaceholderPage title="Customers" description="Customer directory and statistics." />
            }
          />
          <Route
            path="customers/:customerId"
            element={
              <PlaceholderPage
                title="Customer Detail"
                description="Customer statistics and transaction history."
              />
            }
          />
          <Route
            path="rules"
            element={
              <PlaceholderPage
                title="Detection Rules"
                description="Configure rule weights, parameters, and thresholds."
              />
            }
          />
          <Route
            path="cases"
            element={
              <PlaceholderPage
                title="Fraud Cases"
                description="Confirmed fraud and false-positive investigation cases."
              />
            }
          />
          <Route
            path="cases/:caseId"
            element={
              <PlaceholderPage
                title="Case Detail"
                description="Persisted fraud case findings and status history."
              />
            }
          />
          <Route
            path="audit-logs"
            element={
              <PlaceholderPage
                title="Audit Logs"
                description="Append-only security and administrative audit trail."
              />
            }
          />
        </Route>
      </Route>

      <Route path="/403" element={<ForbiddenPage />} />
      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  );
}
