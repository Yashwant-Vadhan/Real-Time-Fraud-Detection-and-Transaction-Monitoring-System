import { useQuery } from '@tanstack/react-query';
import { Activity, ChevronDown, ChevronRight, RotateCcw, Search, User } from 'lucide-react';
import { Fragment, useState, type FormEvent } from 'react';
import { adminAuditApi, parseApiError, queryKeys } from '../../api';
import {
  Badge,
  Button,
  Card,
  EmptyState,
  ErrorState,
  Input,
  Pagination,
  Select,
  Skeleton,
} from '../../components/ui';
import type { AuditLogFilters, AuditLogItem } from '../../types';
import { formatDateTime, toIsoInstant } from '../../utils/format';

const ACTION_OPTIONS = [
  { value: 'USER_REGISTERED', label: 'USER_REGISTERED' },
  { value: 'LOGIN_SUCCESS', label: 'LOGIN_SUCCESS' },
  { value: 'LOGIN_FAILURE', label: 'LOGIN_FAILURE' },
  { value: 'ACCOUNT_LOCKED', label: 'ACCOUNT_LOCKED' },
  { value: 'ADMIN_BOOTSTRAPPED', label: 'ADMIN_BOOTSTRAPPED' },
  { value: 'ALERT_CREATED', label: 'ALERT_CREATED' },
  { value: 'ALERT_NOTE_ADDED', label: 'ALERT_NOTE_ADDED' },
  { value: 'ALERT_STATUS_CHANGED', label: 'ALERT_STATUS_CHANGED' },
  { value: 'RULE_CONFIG_UPDATED', label: 'RULE_CONFIG_UPDATED' },
  { value: 'CLASSIFICATION_THRESHOLDS_UPDATED', label: 'CLASSIFICATION_THRESHOLDS_UPDATED' },
  { value: 'CUSTOMER_STATUS_CHANGED', label: 'CUSTOMER_STATUS_CHANGED' },
  { value: 'SIMULATION_STARTED', label: 'SIMULATION_STARTED' },
  { value: 'SIMULATION_STOPPED', label: 'SIMULATION_STOPPED' },
  { value: 'SCENARIO_RUN', label: 'SCENARIO_RUN' },
] as const;

const ENTITY_OPTIONS = [
  { value: 'USER', label: 'USER' },
  { value: 'ALERT', label: 'ALERT' },
  { value: 'RULE', label: 'RULE' },
  { value: 'THRESHOLDS', label: 'THRESHOLDS' },
  { value: 'CUSTOMER', label: 'CUSTOMER' },
] as const;

const PAGE_SIZE = 20;

interface FilterDraft {
  actor: string;
  action: string;
  entityType: string;
  from: string;
  to: string;
}

const EMPTY_DRAFT: FilterDraft = {
  actor: '',
  action: '',
  entityType: '',
  from: '',
  to: '',
};

function toQueryFilters(draft: FilterDraft, page: number): AuditLogFilters {
  return {
    actor: draft.actor.trim() || undefined,
    action: draft.action || undefined,
    entityType: draft.entityType || undefined,
    from: toIsoInstant(draft.from, false),
    to: toIsoInstant(draft.to, true),
    page,
    size: PAGE_SIZE,
  };
}

function hasDetails(details: AuditLogItem['details']): boolean {
  return Boolean(details && Object.keys(details).length > 0);
}

export function AuditLogsPage() {
  const [draft, setDraft] = useState<FilterDraft>(EMPTY_DRAFT);
  const [applied, setApplied] = useState<FilterDraft>(EMPTY_DRAFT);
  const [page, setPage] = useState(0);
  const [expandedIds, setExpandedIds] = useState<ReadonlySet<number>>(() => new Set());

  const queryFilters = toQueryFilters(applied, page);

  const { data, isLoading, isError, error, refetch, isFetching } = useQuery({
    queryKey: queryKeys.admin.auditLogs(queryFilters),
    queryFn: () => adminAuditApi.list(queryFilters),
  });

  const handleApply = (event: FormEvent) => {
    event.preventDefault();
    setPage(0);
    setExpandedIds(new Set());
    setApplied(draft);
  };

  const handleReset = () => {
    setDraft(EMPTY_DRAFT);
    setApplied(EMPTY_DRAFT);
    setPage(0);
    setExpandedIds(new Set());
  };

  const toggleRow = (id: number) => {
    setExpandedIds((prev) => {
      const next = new Set(prev);
      if (next.has(id)) {
        next.delete(id);
      } else {
        next.add(id);
      }
      return next;
    });
  };

  const hasActiveFilters = Boolean(
    applied.actor || applied.action || applied.entityType || applied.from || applied.to,
  );

  return (
    <div className="space-y-6">
      <header>
        <h1 className="text-xl font-semibold text-text">Audit Logs</h1>
        <p className="mt-1 text-sm text-text-muted">
          Read-only append-only log of authentication, configuration, and investigation events.
        </p>
      </header>

      <Card title="Filters">
        <form onSubmit={handleApply} className="grid gap-4 sm:grid-cols-2 lg:grid-cols-5">
          <Input
            label="Actor email"
            placeholder="Search email..."
            value={draft.actor}
            onChange={(e) => setDraft((prev) => ({ ...prev, actor: e.target.value }))}
          />
          <Select
            label="Action"
            placeholder="All actions"
            options={ACTION_OPTIONS}
            value={draft.action}
            onChange={(e) => setDraft((prev) => ({ ...prev, action: e.target.value }))}
          />
          <Select
            label="Entity type"
            placeholder="All entities"
            options={ENTITY_OPTIONS}
            value={draft.entityType}
            onChange={(e) => setDraft((prev) => ({ ...prev, entityType: e.target.value }))}
          />
          <Input
            label="From date"
            type="date"
            value={draft.from}
            onChange={(e) => setDraft((prev) => ({ ...prev, from: e.target.value }))}
          />
          <Input
            label="To date"
            type="date"
            value={draft.to}
            onChange={(e) => setDraft((prev) => ({ ...prev, to: e.target.value }))}
          />
          <div className="flex flex-wrap items-center gap-2 sm:col-span-2 lg:col-span-5">
            <Button
              type="submit"
              variant="primary"
              size="sm"
              loading={isFetching}
              icon={<Search className="h-3.5 w-3.5" />}
            >
              Apply filters
            </Button>
            <Button
              type="button"
              variant="secondary"
              size="sm"
              onClick={handleReset}
              icon={<RotateCcw className="h-3.5 w-3.5" />}
            >
              Reset
            </Button>
          </div>
        </form>
      </Card>

      <Card title="Audit trail">
        {isLoading ? (
          <div className="space-y-3">
            <Skeleton className="h-10 w-full" label="Loading audit logs" />
            <Skeleton className="h-10 w-full" />
            <Skeleton className="h-10 w-full" />
            <Skeleton className="h-10 w-full" />
          </div>
        ) : isError ? (
          <ErrorState
            title="Unable to load audit logs"
            message={parseApiError(error).message}
            onRetry={() => void refetch()}
          />
        ) : !data || data.content.length === 0 ? (
          <EmptyState
            title="No audit log entries found"
            description={
              hasActiveFilters
                ? 'Try widening or resetting your filter criteria.'
                : 'Audit entries will appear here as actions occur.'
            }
            action={
              hasActiveFilters ? (
                <Button type="button" variant="secondary" size="sm" onClick={handleReset}>
                  Reset filters
                </Button>
              ) : undefined
            }
          />
        ) : (
          <>
            <div className="overflow-x-auto rounded-base border border-border">
              <table className="w-full border-collapse text-left text-sm">
                <thead className="border-b border-border bg-background text-xs uppercase text-text-muted">
                  <tr>
                    <th className="px-4 py-3 font-medium">Timestamp</th>
                    <th className="px-4 py-3 font-medium">Actor</th>
                    <th className="px-4 py-3 font-medium">Action</th>
                    <th className="px-4 py-3 font-medium">Entity</th>
                    <th className="px-4 py-3 text-right font-medium">Details</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-border bg-surface">
                  {data.content.map((row) => {
                    const expanded = expandedIds.has(row.id);
                    const detailAvailable = hasDetails(row.details);
                    return (
                      <Fragment key={row.id}>
                        <tr className="hover:bg-background/60">
                          <td className="whitespace-nowrap px-4 py-3 text-xs text-text-muted">
                            {formatDateTime(row.createdAt)}
                          </td>
                          <td className="px-4 py-3">
                            <div className="flex flex-wrap items-center gap-2">
                              <span className="font-medium text-text">
                                {row.actorEmail ?? 'System'}
                              </span>
                              {row.actorRole && (
                                <Badge
                                  tone="neutral"
                                  icon={<User className="h-3 w-3" />}
                                  label={row.actorRole}
                                />
                              )}
                            </div>
                          </td>
                          <td className="whitespace-nowrap px-4 py-3">
                            <Badge
                              tone="info"
                              icon={<Activity className="h-3 w-3" />}
                              label={row.action}
                            />
                          </td>
                          <td className="px-4 py-3 text-xs text-text-muted">
                            {row.entityType ? (
                              <span>
                                <span className="font-medium text-text">{row.entityType}</span>
                                {row.entityId ? ` · ${row.entityId}` : ''}
                              </span>
                            ) : (
                              '—'
                            )}
                          </td>
                          <td className="px-4 py-3 text-right">
                            {detailAvailable ? (
                              <Button
                                type="button"
                                variant="ghost"
                                size="sm"
                                aria-expanded={expanded}
                                onClick={() => toggleRow(row.id)}
                                icon={
                                  expanded ? (
                                    <ChevronDown className="h-3.5 w-3.5" />
                                  ) : (
                                    <ChevronRight className="h-3.5 w-3.5" />
                                  )
                                }
                              >
                                {expanded ? 'Hide JSON' : 'Show JSON'}
                              </Button>
                            ) : (
                              <span className="text-xs text-text-muted">—</span>
                            )}
                          </td>
                        </tr>
                        {expanded && detailAvailable && (
                          <tr className="bg-background/50">
                            <td colSpan={5} className="px-4 py-3">
                              <pre className="overflow-x-auto rounded-base border border-border bg-surface p-3 text-xs text-text">
                                {JSON.stringify(row.details, null, 2)}
                              </pre>
                            </td>
                          </tr>
                        )}
                      </Fragment>
                    );
                  })}
                </tbody>
              </table>
            </div>

            <Pagination
              page={data.page}
              totalPages={data.totalPages}
              totalElements={data.totalElements}
              size={data.size}
              onPageChange={(nextPage) => {
                setExpandedIds(new Set());
                setPage(nextPage);
              }}
            />
          </>
        )}
      </Card>
    </div>
  );
}
