import { useQuery } from '@tanstack/react-query';
import { ArrowLeft, ExternalLink, FileText, History, MessageSquare } from 'lucide-react';
import { Link, useParams } from 'react-router-dom';
import { adminAlertsApi, parseApiError, queryKeys } from '../../api';
import {
  Card,
  ErrorState,
  InvestigationStatusBadge,
  RiskBadge,
  RiskScoreLabel,
  SeverityBadge,
  Skeleton,
  StatusBadge,
} from '../../components/ui';
import type { ActorSummary } from '../../types';
import { formatDateTime, formatInr } from '../../utils/format';

function formatActor(actor: ActorSummary | string | null | undefined): string {
  if (!actor) {
    return 'System';
  }
  return typeof actor === 'string' ? actor : actor.name;
}

export function FraudCaseDetailPage() {
  const { caseId = '' } = useParams<{ caseId: string }>();

  const { data, isLoading, isError, error, refetch } = useQuery({
    queryKey: queryKeys.admin.caseDetail(caseId),
    queryFn: () => adminAlertsApi.getCase(caseId),
    enabled: Boolean(caseId),
  });

  if (isLoading) {
    return (
      <div className="space-y-6">
        <Skeleton className="h-8 w-52" label="Loading fraud case detail" />
        <Skeleton className="h-36 w-full" />
        <Skeleton className="h-48 w-full" />
      </div>
    );
  }

  if (isError || !data) {
    return (
      <div className="space-y-4">
        <Link
          to="/admin/cases"
          className="inline-flex items-center gap-1.5 text-sm font-medium text-primary hover:underline"
        >
          <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          Back to fraud cases
        </Link>
        <ErrorState
          title="Could not load fraud case"
          message={parseApiError(error).problem.detail}
          onRetry={() => {
            void refetch();
          }}
        />
      </div>
    );
  }

  const { case: caseSummary, alert, transaction, notes, statusHistory } = data;

  return (
    <div className="space-y-6">
      <div>
        <Link
          to="/admin/cases"
          className="inline-flex items-center gap-1.5 text-sm font-medium text-primary hover:underline"
        >
          <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          Back to fraud cases
        </Link>
        <div className="mt-2 flex flex-wrap items-center justify-between gap-4">
          <div>
            <div className="flex flex-wrap items-center gap-2.5">
              <h1 className="text-xl font-semibold text-text">Case #{caseSummary.caseNumber}</h1>
              <InvestigationStatusBadge status={caseSummary.status} />
            </div>
            <p className="mt-1 text-sm text-text-muted">
              Decided by {formatActor(caseSummary.decidedBy)} on{' '}
              {formatDateTime(caseSummary.decidedAt)}
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-3 text-sm">
            <Link
              to={`/admin/alerts/${alert.id}`}
              className="inline-flex items-center gap-1.5 rounded-base border border-border bg-surface px-3 py-1.5 font-medium text-primary hover:bg-background"
            >
              Open alert
              <ExternalLink className="h-3.5 w-3.5" aria-hidden="true" />
            </Link>
            <Link
              to={`/admin/transactions?q=${transaction.id}`}
              className="inline-flex items-center gap-1.5 rounded-base border border-border bg-surface px-3 py-1.5 font-medium text-primary hover:bg-background"
            >
              View transaction
              <ExternalLink className="h-3.5 w-3.5" aria-hidden="true" />
            </Link>
            <Link
              to={`/admin/customers/${alert.customerId}`}
              className="inline-flex items-center gap-1.5 rounded-base border border-border bg-surface px-3 py-1.5 font-medium text-primary hover:bg-background"
            >
              Customer profile
              <ExternalLink className="h-3.5 w-3.5" aria-hidden="true" />
            </Link>
          </div>
        </div>
      </div>

      <Card title="Final findings" description="Recorded decision rationale for this case.">
        <div className="flex items-start gap-3 rounded-base border border-border bg-background p-4 text-sm text-text">
          <FileText className="mt-0.5 h-4 w-4 shrink-0 text-primary" aria-hidden="true" />
          <p className="whitespace-pre-wrap">{caseSummary.finalFindings}</p>
        </div>
      </Card>

      <div className="grid gap-6 lg:grid-cols-2">
        <Card title="Alert summary">
          <dl className="grid grid-cols-2 gap-4 text-sm">
            <div>
              <dt className="text-xs font-medium text-text-muted">Customer</dt>
              <dd className="mt-0.5 font-medium text-text">{alert.customerName}</dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-text-muted">Severity</dt>
              <dd className="mt-0.5">
                <SeverityBadge severity={alert.severity} />
              </dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-text-muted">Risk classification</dt>
              <dd className="mt-0.5">
                <RiskBadge classification={alert.riskClassification} />
              </dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-text-muted">Risk score</dt>
              <dd className="mt-0.5">
                <RiskScoreLabel score={alert.riskScore} />
              </dd>
            </div>
            <div className="col-span-2">
              <dt className="text-xs font-medium text-text-muted">Alert created</dt>
              <dd className="mt-0.5 text-text">{formatDateTime(alert.createdAt)}</dd>
            </div>
          </dl>
        </Card>

        <Card title="Transaction summary">
          <dl className="grid grid-cols-2 gap-4 text-sm">
            <div>
              <dt className="text-xs font-medium text-text-muted">Amount</dt>
              <dd className="tabular-money mt-0.5 font-semibold text-text">
                {formatInr(transaction.amount)}
              </dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-text-muted">Status</dt>
              <dd className="mt-0.5">
                <StatusBadge status={transaction.status} />
              </dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-text-muted">Merchant</dt>
              <dd className="mt-0.5 font-medium text-text">{transaction.merchantName}</dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-text-muted">Type & location</dt>
              <dd className="mt-0.5 text-text">
                {transaction.transactionType} · {transaction.location}
              </dd>
            </div>
            <div className="col-span-2">
              <dt className="text-xs font-medium text-text-muted">Explanation</dt>
              <dd className="mt-0.5 text-xs text-text-muted">
                {transaction.riskAssessment.explanation}
              </dd>
            </div>
          </dl>
        </Card>
      </div>

      <div className="grid gap-6 lg:grid-cols-2">
        <Card title="Investigation notes" description={`${notes.length} note(s) recorded.`}>
          {notes.length === 0 ? (
            <p className="text-sm text-text-muted">No investigation notes recorded.</p>
          ) : (
            <ul className="space-y-3">
              {notes.map((note) => (
                <li
                  key={note.id}
                  className="rounded-base border border-border bg-background p-3.5 text-sm"
                >
                  <div className="flex items-center justify-between gap-2 text-xs text-text-muted">
                    <span className="inline-flex items-center gap-1.5 font-medium text-text">
                      <MessageSquare className="h-3.5 w-3.5" aria-hidden="true" />
                      {note.author.name}
                    </span>
                    <span>{formatDateTime(note.createdAt)}</span>
                  </div>
                  <p className="mt-1.5 whitespace-pre-wrap text-text">{note.note}</p>
                </li>
              ))}
            </ul>
          )}
        </Card>

        <Card title="Status history" description="Complete chronological audit trail.">
          {statusHistory.length === 0 ? (
            <p className="text-sm text-text-muted">No status transitions recorded.</p>
          ) : (
            <ol className="space-y-3">
              {statusHistory.map((entry, idx) => (
                <li
                  key={`${entry.changedAt}-${idx}`}
                  className="rounded-base border border-border bg-background p-3.5 text-sm"
                >
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div className="flex flex-wrap items-center gap-2">
                      <History className="h-3.5 w-3.5 text-text-muted" aria-hidden="true" />
                      <span className="text-xs font-medium text-text-muted">
                        {entry.fromStatus ?? 'CREATED'} →
                      </span>
                      <InvestigationStatusBadge status={entry.toStatus} />
                    </div>
                    <span className="text-xs text-text-muted">
                      {formatDateTime(entry.changedAt)}
                    </span>
                  </div>
                  <p className="mt-1 text-xs text-text-muted">
                    By {formatActor(entry.changedBy)}
                    {entry.comment ? ` — ${entry.comment}` : ''}
                  </p>
                </li>
              ))}
            </ol>
          )}
        </Card>
      </div>
    </div>
  );
}
