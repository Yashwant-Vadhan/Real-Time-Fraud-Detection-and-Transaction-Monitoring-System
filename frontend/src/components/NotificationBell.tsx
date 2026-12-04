import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertTriangle, Bell, CheckCheck, ShieldAlert } from 'lucide-react';
import { useEffect, useId, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { customerApi, parseApiError, queryKeys } from '../api';
import { useToast } from '../hooks/useToast';
import type { NotificationItem } from '../types';
import { formatDateTime } from '../utils/format';
import { Button, EmptyState, ErrorState, Skeleton } from './ui';

const POLL_INTERVAL_MS = 15_000;

export function NotificationBell() {
  const [open, setOpen] = useState(false);
  const containerRef = useRef<HTMLDivElement>(null);
  const triggerRef = useRef<HTMLButtonElement>(null);
  const panelId = useId();
  const queryClient = useQueryClient();
  const navigate = useNavigate();
  const { pushToast } = useToast();

  const unreadQuery = useQuery({
    queryKey: queryKeys.customer.notifications({ unreadOnly: true, page: 0, size: 1 }),
    queryFn: () => customerApi.listNotifications({ unreadOnly: true, page: 0, size: 1 }),
    refetchInterval: POLL_INTERVAL_MS,
  });

  const listQuery = useQuery({
    queryKey: queryKeys.customer.notifications({ page: 0, size: 10 }),
    queryFn: () => customerApi.listNotifications({ page: 0, size: 10 }),
    refetchInterval: POLL_INTERVAL_MS,
  });

  const unreadCount = unreadQuery.data?.totalElements ?? 0;
  const liveMessage = unreadQuery.isSuccess
    ? unreadCount === 0
      ? 'All notifications read.'
      : `${unreadCount} unread notification${unreadCount === 1 ? '' : 's'}.`
    : '';

  useEffect(() => {
    if (!open) {
      return;
    }
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setOpen(false);
        triggerRef.current?.focus();
      }
    };
    const onPointerDown = (event: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setOpen(false);
      }
    };
    document.addEventListener('keydown', onKeyDown);
    document.addEventListener('mousedown', onPointerDown);
    return () => {
      document.removeEventListener('keydown', onKeyDown);
      document.removeEventListener('mousedown', onPointerDown);
    };
  }, [open]);

  const invalidateNotifications = async () => {
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: ['customer', 'notifications'] }),
      queryClient.invalidateQueries({ queryKey: queryKeys.customer.overview }),
    ]);
  };

  const markOneMutation = useMutation({
    mutationFn: (id: string) => customerApi.markNotificationRead(id),
    onSuccess: () => {
      void invalidateNotifications();
    },
    onError: (err) => {
      pushToast('error', parseApiError(err).message);
    },
  });

  const markAllMutation = useMutation({
    mutationFn: () => customerApi.markAllNotificationsRead(),
    onSuccess: () => {
      void invalidateNotifications();
    },
    onError: (err) => {
      pushToast('error', parseApiError(err).message);
    },
  });

  const handleItemClick = (item: NotificationItem) => {
    if (!item.read) {
      markOneMutation.mutate(item.id);
    }
    setOpen(false);
    navigate('/customer/alerts');
  };

  const items = listQuery.data?.content ?? [];

  return (
    <div ref={containerRef} className="relative">
      <span className="sr-only" aria-live="polite" aria-atomic="true">
        {liveMessage}
      </span>

      <button
        ref={triggerRef}
        type="button"
        aria-haspopup="true"
        aria-expanded={open}
        aria-controls={panelId}
        aria-label={unreadCount > 0 ? `Notifications (${unreadCount} unread)` : 'Notifications'}
        onClick={() => setOpen((prev) => !prev)}
        className="relative inline-flex items-center justify-center rounded-base border border-border bg-surface p-2 text-text-muted transition-colors duration-150 hover:bg-background hover:text-text"
      >
        <Bell className="h-4 w-4" aria-hidden="true" />
        {unreadCount > 0 && (
          <span className="absolute -top-1.5 -right-1.5 inline-flex min-w-5 items-center justify-center rounded-full bg-high-risk px-1.5 py-0.5 text-[10px] font-semibold text-surface tabular-nums">
            {unreadCount > 99 ? '99+' : unreadCount}
          </span>
        )}
      </button>

      {open && (
        <div
          id={panelId}
          role="region"
          aria-label="Notifications"
          className="absolute right-0 z-40 mt-2 w-80 rounded-card border border-border bg-surface shadow-card sm:w-96"
        >
          <div className="flex items-center justify-between border-b border-border px-4 py-3">
            <h2 className="text-sm font-semibold text-text">
              Notifications {unreadCount > 0 ? `(${unreadCount} unread)` : ''}
            </h2>
            {unreadCount > 0 && (
              <Button
                type="button"
                variant="ghost"
                size="sm"
                loading={markAllMutation.isPending}
                onClick={() => markAllMutation.mutate()}
                icon={<CheckCheck className="h-3.5 w-3.5" />}
              >
                Mark all read
              </Button>
            )}
          </div>

          <div className="max-h-96 overflow-y-auto">
            {listQuery.isLoading ? (
              <div className="space-y-2 p-4">
                <Skeleton className="h-14 w-full" label="Loading notifications" />
                <Skeleton className="h-14 w-full" />
              </div>
            ) : listQuery.isError ? (
              <div className="p-4">
                <ErrorState
                  title="Unable to load notifications"
                  message={parseApiError(listQuery.error).message}
                  onRetry={() => void listQuery.refetch()}
                />
              </div>
            ) : items.length === 0 ? (
              <div className="p-4">
                <EmptyState
                  title="No notifications"
                  description="Alerts from flagged or blocked transactions will appear here."
                />
              </div>
            ) : (
              <ul className="divide-y divide-border">
                {items.map((item) => {
                  const isHighRisk = item.type === 'ALERT_HIGH_RISK';
                  return (
                    <li key={item.id}>
                      <button
                        type="button"
                        onClick={() => handleItemClick(item)}
                        className={[
                          'flex w-full items-start gap-3 px-4 py-3 text-left transition-colors duration-150 hover:bg-background',
                          item.read ? 'bg-surface' : 'bg-primary-soft/30',
                        ].join(' ')}
                      >
                        <span className="mt-0.5 shrink-0" aria-hidden="true">
                          {isHighRisk ? (
                            <ShieldAlert className="h-4 w-4 text-high-risk" />
                          ) : (
                            <AlertTriangle className="h-4 w-4 text-suspicious" />
                          )}
                        </span>
                        <span className="min-w-0 flex-1">
                          <span className="flex items-center justify-between gap-2">
                            <span className="truncate text-xs font-semibold text-text">
                              {item.title}
                            </span>
                            {!item.read && (
                              <span
                                className="h-2 w-2 shrink-0 rounded-full bg-primary"
                                aria-label="Unread"
                              />
                            )}
                          </span>
                          <span className="mt-0.5 block text-xs text-text-muted">
                            {item.message}
                          </span>
                          <span className="mt-1 block text-[11px] text-text-muted">
                            {formatDateTime(item.createdAt)}
                          </span>
                        </span>
                      </button>
                    </li>
                  );
                })}
              </ul>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
