import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  AlertTriangle,
  ArrowLeft,
  Briefcase,
  CheckCircle2,
  Clock,
  FileText,
  Info,
  MessageSquarePlus,
  RefreshCw,
  User,
} from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Link, useParams } from 'react-router-dom';
import { adminAlertsApi, adminCustomersApi, parseApiError, queryKeys } from '../../api';
import {
  Badge,
  Button,
  Card,
  EmptyState,
  ErrorState,
  InvestigationStatusBadge,
  Modal,
  RiskBadge,
  RiskScoreLabel,
  Select,
  SeverityBadge,
  Skeleton,
  StatusBadge,
  Table,
  type TableColumn,
} from '../../components/ui';
import { useToast } from '../../hooks/useToast';
import type {
  AdminAlertDetailResponse,
  InvestigationStatus,
  TransactionResponse,
} from '../../types';
import { formatCaseNumber, formatDateTime, formatInr } from '../../utils/format';

interface TransitionOption {
  value: InvestigationStatus;
  label: string;
  requiresFindings: boolean;
}

function getAllowedTransitions(current: InvestigationStatus): readonly TransitionOption[] {
  if (current === 'UNDER_INVESTIGATION') {
    return [
      { value: 'CONFIRMED_FRAUD', label: 'Confirm Fraud', requiresFindings: true },
      { value: 'FALSE_POSITIVE', label: 'Mark False Positive', requiresFindings: true },
    ];
  }
  return [{ value: 'UNDER_INVESTIGATION', label: 'Reopen Investigation', requiresFindings: false }];
}

export function AlertDetailPage() {
  const { alertId = '' } = useParams<{ alertId: string }>();
  const queryClient = useQueryClient();
  const { pushToast } = useToast();

  const [noteText, setNoteText] = useState('');
  const [noteError, setNoteError] = useState<string | null>(null);

  const [selectedStatus, setSelectedStatus] = useState<InvestigationStatus | ''>('');
  const [statusComment, setStatusComment] = useState('');
  const [statusFieldError, setStatusFieldError] = useState<string | null>(null);
  const [conflictBanner, setConflictBanner] = useState<string | null>(null);
  const [confirmOpen, setConfirmOpen] = useState(false);

  const alertQuery = useQuery({
    queryKey: queryKeys.admin.alertDetail(alertId),
    queryFn: () => adminAlertsApi.getAlert(alertId),
    enabled: Boolean(alertId),
  });

  const customerId = alertQuery.data?.customer.id ?? '';
  const historyFilters = { page: 0, size: 10 };
  const customerTxQuery = useQuery({
    queryKey: queryKeys.admin.customerTransactions(customerId, historyFilters),
    queryFn: () => adminCustomersApi.listTransactions(customerId, historyFilters),
    enabled: Boolean(customerId),
  });

  const addNoteMutation = useMutation({
    mutationFn: (note: string) => adminAlertsApi.addNote(alertId, { note }),
    onSuccess: (createdNote) => {
      pushToast('success', 'Investigation note added.');
      setNoteText('');
      setNoteError(null);
      queryClient.setQueryData<AdminAlertDetailResponse>(
        queryKeys.admin.alertDetail(alertId),
        (prev) => (prev ? { ...prev, notes: [...prev.notes, createdNote] } : prev),
      );
    },
    onError: (err) => {
      const apiErr = parseApiError(err);
      setNoteError(apiErr.fieldErrors.note ?? apiErr.message);
      pushToast('error', apiErr.message);
    },
  });

  const changeStatusMutation = useMutation({
    mutationFn: (input: { status: InvestigationStatus; findings?: string; reason?: string }) =>
      adminAlertsApi.changeStatus(alertId, input),
    onSuccess: (updated) => {
      pushToast('success', `Alert status updated to ${updated.alert.investigationStatus}.`);
      queryClient.setQueryData(queryKeys.admin.alertDetail(alertId), updated);
      void queryClient.invalidateQueries({ queryKey: ['admin', 'alerts'] });
      void queryClient.invalidateQueries({ queryKey: ['admin', 'cases'] });
      setConfirmOpen(false);
      setSelectedStatus('');
      setStatusComment('');
      setStatusFieldError(null);
      setConflictBanner(null);
    },
    onError: (err) => {
      const apiErr = parseApiError(err);
      setConfirmOpen(false);
      if (apiErr.status === 409 || apiErr.code === 'INVALID_STATUS_TRANSITION') {
        const msg = apiErr.message || 'This transition is no longer valid — reload the alert.';
        setConflictBanner(msg);
        pushToast('error', msg);
        return;
      }
      setStatusFieldError(
        apiErr.fieldErrors.findings ?? apiErr.fieldErrors.reason ?? apiErr.message,
      );
      pushToast('error', apiErr.message);
    },
  });

  const customerTxColumns: readonly TableColumn<TransactionResponse>[] = [
    {
      key: 'timestamp',
      header: 'Date',
      render: (tx) => (
        <span className="whitespace-nowrap text-xs text-text-muted">
          {formatDateTime(tx.transactionTimestamp)}
        </span>
      ),
    },
    {
      key: 'merchant',
      header: 'Merchant',
      render: (tx) => <span className="text-xs font-medium text-text">{tx.merchantName}</span>,
    },
    {
      key: 'amount',
      header: 'Amount',
      align: 'right',
      render: (tx) => (
        <span className="tabular-money text-xs font-medium text-text">{formatInr(tx.amount)}</span>
      ),
    },
    {
      key: 'risk',
      header: 'Risk',
      render: (tx) => <RiskBadge classification={tx.riskClassification} />,
    },
    {
      key: 'status',
      header: 'Status',
      render: (tx) => <StatusBadge status={tx.status} />,
    },
  ];

  if (alertQuery.isLoading) {
    return (
      <div className="space-y-6">
        <Skeleton className="h-20 w-full" label="Loading alert header" />
        <div className="grid gap-6 lg:grid-cols-3">
          <Skeleton className="h-80 w-full lg:col-span-2" label="Loading transaction breakdown" />
          <Skeleton className="h-80 w-full" label="Loading customer panel" />
        </div>
        <Skeleton className="h-64 w-full" label="Loading investigation workflow" />
      </div>
    );
  }

  if (alertQuery.isError) {
    return (
      <ErrorState
        title="Unable to load alert detail"
        message={parseApiError(alertQuery.error).message}
        onRetry={() => void alertQuery.refetch()}
      />
    );
  }

  const data = alertQuery.data;
  if (!data) {
    return (
      <EmptyState
        title="Alert not found"
        description="The requested fraud alert could not be loaded."
        icon={<AlertTriangle className="h-6 w-6" />}
      />
    );
  }

  const allowedTransitions = getAllowedTransitions(data.alert.investigationStatus);
  const effectiveStatus =
    selectedStatus && allowedTransitions.some((t) => t.value === selectedStatus)
      ? selectedStatus
      : allowedTransitions[0].value;
  const activeOption =
    allowedTransitions.find((t) => t.value === effectiveStatus) ?? allowedTransitions[0];
  const isFinalizing = activeOption.requiresFindings;
  const minLen = isFinalizing ? 10 : 5;
  const maxLen = isFinalizing ? 2000 : 500;
  const fieldLabel = isFinalizing ? 'Findings' : 'Reopen Reason';

  const handleAddNoteSubmit = (event: FormEvent) => {
    event.preventDefault();
    const trimmed = noteText.trim();
    if (trimmed.length < 1 || trimmed.length > 2000) {
      setNoteError('Note must be between 1 and 2000 characters.');
      return;
    }
    setNoteError(null);
    addNoteMutation.mutate(trimmed);
  };

  const handleRequestStatusChange = (event: FormEvent) => {
    event.preventDefault();
    const trimmed = statusComment.trim();
    if (trimmed.length < minLen || trimmed.length > maxLen) {
      setStatusFieldError(`${fieldLabel} must be between ${minLen} and ${maxLen} characters.`);
      return;
    }
    setStatusFieldError(null);
    setConfirmOpen(true);
  };

  const handleConfirmStatusChange = () => {
    const trimmed = statusComment.trim();
    changeStatusMutation.mutate(
      isFinalizing
        ? { status: effectiveStatus, findings: trimmed }
        : { status: effectiveStatus, reason: trimmed },
    );
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div className="space-y-2">
          <Link
            to="/admin/alerts"
            className="inline-flex items-center gap-1.5 text-xs font-medium text-primary hover:underline"
          >
            <ArrowLeft className="h-3.5 w-3.5" aria-hidden="true" />
            Back to Fraud Alerts
          </Link>
          <div className="flex flex-wrap items-center gap-3">
            <h1 className="text-xl font-semibold text-text">Alert Investigation</h1>
            <RiskScoreLabel score={data.alert.riskScore} />
            <RiskBadge classification={data.alert.riskClassification} />
            <SeverityBadge severity={data.alert.severity} />
            <InvestigationStatusBadge status={data.alert.investigationStatus} />
          </div>
          <p className="text-xs text-text-muted">
            Alert <span className="font-mono">{data.alert.id}</span> · Created{' '}
            {formatDateTime(data.alert.createdAt)}
          </p>
        </div>

        <Button
          variant="secondary"
          size="sm"
          icon={
            <RefreshCw className={alertQuery.isFetching ? 'h-4 w-4 animate-spin' : 'h-4 w-4'} />
          }
          disabled={alertQuery.isFetching}
          onClick={() => void alertQuery.refetch()}
        >
          Refresh
        </Button>
      </div>

      {/* Immutability notice */}
      <div className="flex items-start gap-2.5 rounded-card border border-info/30 bg-info-soft/50 px-4 py-3 text-xs text-text">
        <Info className="mt-0.5 h-4 w-4 shrink-0 text-info" aria-hidden="true" />
        <p>
          <strong>Audit invariant:</strong> Investigation outcomes update the alert and fraud case
          only. The transaction status (currently <strong>{data.transaction.status}</strong>), risk
          score, and original risk assessment remain unchanged.
        </p>
      </div>

      <div className="grid gap-6 lg:grid-cols-3">
        {/* Transaction & Rule Breakdown */}
        <div className="space-y-6 lg:col-span-2">
          <Card
            title="Transaction & Rule Breakdown"
            description={`Transaction ${data.transaction.id}`}
            action={<StatusBadge status={data.transaction.status} />}
          >
            <div className="space-y-5">
              <dl className="grid grid-cols-2 gap-4 text-sm sm:grid-cols-3">
                <div>
                  <dt className="text-xs text-text-muted">Amount</dt>
                  <dd className="tabular-money font-semibold text-text">
                    {formatInr(data.transaction.amount)}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs text-text-muted">Merchant</dt>
                  <dd className="font-medium text-text">{data.transaction.merchantName}</dd>
                </div>
                <div>
                  <dt className="text-xs text-text-muted">Type / Source</dt>
                  <dd className="text-text">
                    {data.transaction.transactionType} · {data.transaction.source}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs text-text-muted">Location</dt>
                  <dd className="text-text">{data.transaction.location}</dd>
                </div>
                <div>
                  <dt className="text-xs text-text-muted">Timestamp</dt>
                  <dd className="text-text">
                    {formatDateTime(data.transaction.transactionTimestamp)}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs text-text-muted">Raw / Final Score</dt>
                  <dd className="font-medium text-text">
                    {data.transaction.riskAssessment.rawScore} →{' '}
                    {data.transaction.riskAssessment.riskScore}/100
                  </dd>
                </div>
              </dl>

              <div className="rounded-base border border-border bg-background p-3">
                <p className="text-xs font-medium text-text-muted">Assessment Explanation</p>
                <p className="mt-1 text-sm text-text">
                  {data.transaction.riskAssessment.explanation}
                </p>
              </div>

              <div>
                <h3 className="mb-2 text-sm font-semibold text-text">Triggered Rules</h3>
                {data.transaction.riskAssessment.triggeredRules.length === 0 ? (
                  <p className="text-xs text-text-muted">No rules triggered.</p>
                ) : (
                  <div className="space-y-2">
                    {data.transaction.riskAssessment.triggeredRules.map((rule) => (
                      <div
                        key={rule.ruleCode}
                        className="rounded-base border border-border p-3 text-sm"
                      >
                        <div className="flex flex-wrap items-center justify-between gap-2">
                          <span className="font-semibold text-text">
                            {rule.ruleName}{' '}
                            <span className="font-mono text-xs text-text-muted">
                              ({rule.ruleCode})
                            </span>
                          </span>
                          <Badge
                            tone="info"
                            icon={<CheckCircle2 className="h-3 w-3" />}
                            label={`+${rule.contribution} (weight ${rule.weight})`}
                          />
                        </div>
                        <p className="mt-1 text-xs text-text-muted">{rule.reason}</p>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            </div>
          </Card>

          {/* Investigation Notes */}
          <Card
            title="Investigation Notes"
            description="Append-only analyst notes recorded during investigation."
          >
            <div className="space-y-4">
              {data.notes.length === 0 ? (
                <p className="text-xs text-text-muted">No investigation notes yet.</p>
              ) : (
                <ul className="space-y-3">
                  {data.notes.map((note) => (
                    <li
                      key={note.id}
                      className="rounded-base border border-border bg-background p-3 text-sm"
                    >
                      <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-text-muted">
                        <span className="font-medium text-text">{note.author.name}</span>
                        <span>{formatDateTime(note.createdAt)}</span>
                      </div>
                      <p className="mt-1.5 whitespace-pre-wrap text-text">{note.note}</p>
                    </li>
                  ))}
                </ul>
              )}

              <form
                onSubmit={handleAddNoteSubmit}
                className="space-y-2 border-t border-border pt-4"
              >
                <label htmlFor="add-note-textarea" className="block text-sm font-medium text-text">
                  Add Investigation Note
                </label>
                <textarea
                  id="add-note-textarea"
                  rows={3}
                  value={noteText}
                  onChange={(e) => {
                    setNoteText(e.target.value);
                    if (noteError) {
                      setNoteError(null);
                    }
                  }}
                  placeholder="Document outreach, verification steps, or evidence (1–2000 characters)..."
                  className={[
                    'w-full rounded-base border bg-surface px-3 py-2 text-sm text-text',
                    noteError ? 'border-high-risk' : 'border-border',
                  ].join(' ')}
                />
                {noteError && (
                  <p role="alert" className="text-xs font-medium text-high-risk">
                    {noteError}
                  </p>
                )}
                <div className="flex items-center justify-between gap-2">
                  <span className="text-xs text-text-muted">{noteText.trim().length} / 2000</span>
                  <Button
                    type="submit"
                    size="sm"
                    loading={addNoteMutation.isPending}
                    icon={<MessageSquarePlus className="h-4 w-4" />}
                  >
                    Add Note
                  </Button>
                </div>
              </form>
            </div>
          </Card>

          {/* Status History Timeline */}
          <Card
            title="Status History"
            description="Chronological audit trail of alert transitions."
          >
            {data.statusHistory.length === 0 ? (
              <p className="text-xs text-text-muted">No status history recorded.</p>
            ) : (
              <ol className="space-y-3">
                {data.statusHistory.map((entry, idx) => (
                  <li
                    key={`${entry.changedAt}-${idx}`}
                    className="flex flex-col gap-1 rounded-base border border-border p-3 text-sm"
                  >
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <div className="flex flex-wrap items-center gap-2 text-xs font-medium text-text">
                        <Clock className="h-3.5 w-3.5 text-text-muted" aria-hidden="true" />
                        <span>{entry.fromStatus ?? 'INITIAL'}</span>
                        <span>→</span>
                        <InvestigationStatusBadge status={entry.toStatus} />
                      </div>
                      <span className="text-xs text-text-muted">
                        {formatDateTime(entry.changedAt)}
                      </span>
                    </div>
                    <p className="text-xs text-text-muted">
                      By{' '}
                      <strong className="text-text">
                        {entry.changedBy ? entry.changedBy.name : 'System'}
                      </strong>
                    </p>
                    {entry.comment && <p className="mt-1 text-xs text-text">{entry.comment}</p>}
                  </li>
                ))}
              </ol>
            )}
          </Card>
        </div>

        {/* Right Column: Change Status, Case Card, Customer Panel & Recent History */}
        <div className="space-y-6">
          {/* Change Status Panel */}
          <Card
            title="Change Investigation Status"
            description="Only valid state-machine transitions are offered."
          >
            <form onSubmit={handleRequestStatusChange} className="space-y-4">
              {conflictBanner && (
                <div
                  role="alert"
                  className="flex flex-wrap items-center justify-between gap-2 rounded-base border border-high-risk/40 bg-high-risk-soft p-3 text-xs text-high-risk"
                >
                  <span>{conflictBanner}</span>
                  <Button
                    type="button"
                    size="sm"
                    variant="secondary"
                    onClick={() => void alertQuery.refetch()}
                  >
                    Reload
                  </Button>
                </div>
              )}

              <Select
                label="Next Status"
                value={effectiveStatus}
                options={allowedTransitions.map((opt) => ({
                  value: opt.value,
                  label: opt.label,
                }))}
                onChange={(e) => {
                  setSelectedStatus(e.target.value as InvestigationStatus);
                  setStatusFieldError(null);
                  setConflictBanner(null);
                }}
              />

              <div className="flex flex-col gap-1.5">
                <label htmlFor="status-comment" className="text-sm font-medium text-text">
                  {fieldLabel} <span className="text-high-risk">*</span>
                </label>
                <textarea
                  id="status-comment"
                  rows={4}
                  value={statusComment}
                  onChange={(e) => {
                    setStatusComment(e.target.value);
                    if (statusFieldError) {
                      setStatusFieldError(null);
                    }
                  }}
                  placeholder={
                    isFinalizing
                      ? 'Document final investigation findings (10–2000 characters)...'
                      : 'Explain why this investigation is being reopened (5–500 characters)...'
                  }
                  className={[
                    'w-full rounded-base border bg-surface px-3 py-2 text-sm text-text',
                    statusFieldError ? 'border-high-risk' : 'border-border',
                  ].join(' ')}
                />
                {statusFieldError && (
                  <p role="alert" className="text-xs font-medium text-high-risk">
                    {statusFieldError}
                  </p>
                )}
                <p className="text-xs text-text-muted">
                  {statusComment.trim().length} / {maxLen} (min {minLen} characters)
                </p>
              </div>

              <Button type="submit" className="w-full" loading={changeStatusMutation.isPending}>
                {activeOption.label}
              </Button>
            </form>
          </Card>

          {/* Fraud Case Card */}
          {data.case && (
            <Card
              title={`Fraud Case ${formatCaseNumber(data.case.caseNumber)}`}
              action={<InvestigationStatusBadge status={data.case.status} />}
            >
              <div className="space-y-3 text-sm">
                <div>
                  <p className="text-xs text-text-muted">Final Findings</p>
                  <p className="mt-1 whitespace-pre-wrap text-text">{data.case.finalFindings}</p>
                </div>
                <div className="flex items-center justify-between text-xs text-text-muted">
                  <span>
                    Decided by{' '}
                    <strong className="text-text">
                      {typeof data.case.decidedBy === 'string'
                        ? data.case.decidedBy
                        : data.case.decidedBy.name}
                    </strong>
                  </span>
                  <span>{formatDateTime(data.case.decidedAt)}</span>
                </div>
                <Link
                  to={`/admin/cases/${data.case.id}`}
                  className="inline-flex items-center gap-1.5 text-xs font-medium text-primary hover:underline"
                >
                  <Briefcase className="h-3.5 w-3.5" aria-hidden="true" />
                  Open Fraud Case
                </Link>
              </div>
            </Card>
          )}

          {/* Customer Panel */}
          <Card
            title="Customer"
            action={
              <Link
                to={`/admin/customers/${data.customer.id}`}
                className="inline-flex items-center gap-1 text-xs font-medium text-primary hover:underline"
              >
                <User className="h-3.5 w-3.5" aria-hidden="true" />
                View Profile
              </Link>
            }
          >
            <dl className="space-y-2 text-sm">
              <div className="flex justify-between gap-2">
                <dt className="text-text-muted">Name</dt>
                <dd className="font-medium text-text">{data.customer.name}</dd>
              </div>
              <div className="flex justify-between gap-2">
                <dt className="text-text-muted">Email</dt>
                <dd className="text-text">{data.customer.email}</dd>
              </div>
              <div className="flex justify-between gap-2">
                <dt className="text-text-muted">Location</dt>
                <dd className="text-text">{data.customer.registeredLocation}</dd>
              </div>
              <div className="flex justify-between gap-2">
                <dt className="text-text-muted">Total Transactions</dt>
                <dd className="font-medium text-text">{data.customer.totalTransactions}</dd>
              </div>
            </dl>
          </Card>

          {/* Customer Recent Transaction History (D14, last 10) */}
          <Card
            title="Customer Recent History"
            description="Last 10 transactions for this customer."
          >
            {customerTxQuery.isLoading ? (
              <Skeleton className="h-40 w-full" label="Loading customer transaction history" />
            ) : customerTxQuery.isError ? (
              <ErrorState
                title="Unable to load history"
                message={parseApiError(customerTxQuery.error).message}
                onRetry={() => void customerTxQuery.refetch()}
              />
            ) : !customerTxQuery.data || customerTxQuery.data.content.length === 0 ? (
              <EmptyState
                title="No transactions"
                description="No recent transactions found."
                icon={<FileText className="h-5 w-5" />}
              />
            ) : (
              <Table
                columns={customerTxColumns}
                data={customerTxQuery.data.content}
                rowKey={(tx) => tx.id}
                caption="Customer last 10 transactions"
              />
            )}
          </Card>
        </div>
      </div>

      {/* Confirmation Modal */}
      <Modal
        isOpen={confirmOpen}
        onClose={() => setConfirmOpen(false)}
        title={`Confirm ${activeOption.label}`}
        footer={
          <>
            <Button variant="secondary" size="sm" onClick={() => setConfirmOpen(false)}>
              Cancel
            </Button>
            <Button
              variant={effectiveStatus === 'CONFIRMED_FRAUD' ? 'danger' : 'primary'}
              size="sm"
              loading={changeStatusMutation.isPending}
              onClick={handleConfirmStatusChange}
            >
              Confirm Transition
            </Button>
          </>
        }
      >
        <div className="space-y-3 text-sm">
          <p className="text-text">
            Transition alert from <strong>{data.alert.investigationStatus}</strong> to{' '}
            <strong>{effectiveStatus}</strong>?
          </p>
          <div className="rounded-base border border-border bg-background p-3 text-xs text-text">
            <p className="font-medium text-text-muted">{fieldLabel}</p>
            <p className="mt-1 whitespace-pre-wrap">{statusComment.trim()}</p>
          </div>
          <p className="text-xs text-text-muted">
            The transaction status ({data.transaction.status}) and risk assessment will remain
            unchanged.
          </p>
        </div>
      </Modal>
    </div>
  );
}
