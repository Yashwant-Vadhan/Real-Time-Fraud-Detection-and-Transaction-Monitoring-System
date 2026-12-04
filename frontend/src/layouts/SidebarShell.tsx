import { LogOut, Menu, ShieldAlert, X } from 'lucide-react';
import { useCallback, useRef, useState, type ReactNode } from 'react';
import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { Button } from '../components/ui';
import { useAuth } from '../hooks/useAuth';
import { useFocusTrap } from '../hooks/useFocusTrap';

export interface NavItem {
  readonly to: string;
  readonly label: string;
  readonly icon: ReactNode;
  readonly end?: boolean;
}

export interface SidebarShellProps {
  portalLabel: string;
  navItems: readonly NavItem[];
  headerRight?: ReactNode;
}

/**
 * Responsive application shell (DESIGN §11.3):
 * persistent left sidebar at >= 1024px (lg); accessible slide-over drawer below 1024px.
 */
export function SidebarShell({ portalLabel, navItems, headerRight }: SidebarShellProps) {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const [mobileOpen, setMobileOpen] = useState(false);
  const drawerRef = useRef<HTMLDivElement>(null);

  const closeMobile = useCallback(() => {
    setMobileOpen(false);
  }, []);

  useFocusTrap(drawerRef, mobileOpen, closeMobile);

  function handleLogout() {
    logout();
    navigate('/login', { replace: true });
  }

  const navList = (onNavigate?: () => void) => (
    <nav aria-label={`${portalLabel} navigation`} className="flex-1 space-y-1 px-3 py-4">
      {navItems.map((item) => (
        <NavLink
          key={item.to}
          to={item.to}
          end={item.end}
          onClick={onNavigate}
          className={({ isActive }) =>
            [
              'flex items-center gap-3 rounded-base px-3 py-2 text-sm font-medium transition-colors duration-150',
              isActive
                ? 'bg-primary-soft text-primary'
                : 'text-text-muted hover:bg-background hover:text-text',
            ].join(' ')
          }
        >
          <span className="shrink-0" aria-hidden="true">
            {item.icon}
          </span>
          <span>{item.label}</span>
        </NavLink>
      ))}
    </nav>
  );

  return (
    <div className="min-h-screen bg-background text-text">
      <a
        href="#main-content"
        className="sr-only focus:not-sr-only focus:fixed focus:top-3 focus:left-3 focus:z-50 focus:rounded-base focus:bg-primary focus:px-4 focus:py-2 focus:text-sm focus:font-medium focus:text-surface"
      >
        Skip to main content
      </a>

      {/* Desktop persistent sidebar (>= 1024px) */}
      <aside className="fixed inset-y-0 left-0 z-30 hidden w-64 flex-col border-r border-border bg-surface lg:flex">
        <div className="flex h-16 items-center gap-2.5 border-b border-border px-5">
          <ShieldAlert className="h-5 w-5 text-primary" aria-hidden="true" />
          <div className="min-w-0">
            <p className="truncate text-sm font-semibold text-text">Fraud Monitor</p>
            <p className="truncate text-xs text-text-muted">{portalLabel}</p>
          </div>
        </div>
        {navList()}
        <div className="border-t border-border p-4">
          <p className="truncate text-xs font-medium text-text">{user?.name}</p>
          <p className="truncate text-xs text-text-muted">{user?.email}</p>
        </div>
      </aside>

      {/* Mobile/tablet slide-over sidebar (< 1024px) */}
      {mobileOpen && (
        <div
          className="fixed inset-0 z-50 flex bg-text/50 lg:hidden"
          onClick={(event) => {
            if (event.target === event.currentTarget) {
              closeMobile();
            }
          }}
        >
          <div
            ref={drawerRef}
            role="dialog"
            aria-modal="true"
            aria-label={`${portalLabel} menu`}
            tabIndex={-1}
            className="flex h-full w-72 max-w-[85vw] flex-col border-r border-border bg-surface shadow-card"
          >
            <div className="flex h-16 items-center justify-between border-b border-border px-4">
              <div className="flex items-center gap-2">
                <ShieldAlert className="h-5 w-5 text-primary" aria-hidden="true" />
                <span className="text-sm font-semibold text-text">{portalLabel}</span>
              </div>
              <button
                type="button"
                onClick={closeMobile}
                aria-label="Close navigation menu"
                className="rounded-base p-1.5 text-text-muted hover:bg-background hover:text-text"
              >
                <X className="h-5 w-5" aria-hidden="true" />
              </button>
            </div>
            {navList(closeMobile)}
            <div className="border-t border-border p-4">
              <p className="truncate text-xs font-medium text-text">{user?.name}</p>
              <p className="truncate text-xs text-text-muted">{user?.email}</p>
            </div>
          </div>
        </div>
      )}

      {/* Main area */}
      <div className="flex min-h-screen flex-col lg:pl-64">
        <header className="sticky top-0 z-20 flex h-16 items-center justify-between gap-3 border-b border-border bg-surface px-4 md:px-6">
          <div className="flex items-center gap-3">
            <button
              type="button"
              onClick={() => setMobileOpen(true)}
              aria-label="Open navigation menu"
              aria-expanded={mobileOpen}
              className="rounded-base p-2 text-text-muted hover:bg-background hover:text-text lg:hidden"
            >
              <Menu className="h-5 w-5" aria-hidden="true" />
            </button>
            <span className="text-sm font-semibold text-text lg:hidden">{portalLabel}</span>
            <span className="hidden rounded-full bg-info-soft px-2.5 py-0.5 text-xs font-medium text-info md:inline-block">
              Simulated transactions only
            </span>
          </div>

          <div className="flex items-center gap-2 md:gap-3">
            {headerRight}
            <Button
              variant="ghost"
              size="sm"
              onClick={handleLogout}
              icon={<LogOut className="h-4 w-4" />}
            >
              Sign out
            </Button>
          </div>
        </header>

        <main id="main-content" className="mx-auto w-full max-w-7xl flex-1 p-4 md:p-6">
          <Outlet />
        </main>
      </div>
    </div>
  );
}
