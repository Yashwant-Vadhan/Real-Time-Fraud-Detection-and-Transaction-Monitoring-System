import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  AlertCircle,
  AlertTriangle,
  CheckCircle2,
  CreditCard,
  RotateCcw,
  Send,
  ShieldAlert,
  ShieldCheck,
} from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { authApi, customerApi, parseApiError, queryKeys } from '../../../api';
import {
  Button,
  Card,
  EmptyState,
  ErrorState,
  Input,
  RiskBadge,
  RiskScoreLabel,
  Select,
  Skeleton,
  StatusBadge,
} from '../../../components/ui';
import { useToast } from '../../../hooks/useToast';
import type {
  CustomerTransactionDetailResponse,
  ManualTransactionRequest,
  TransactionStatus,
  TransactionType,
} from '../../../types';
import { formatDateTime, formatInr } from '../../../utils/format';

const TRANSACTION_TYPE_OPTIONS: ReadonlyArray<{ value: TransactionType; label: string }> = [
  { value: 'UPI', label: 'UPI' },
  { value: 'CARD', label: 'Card' },
];

const AMOUNT_REGEX = /^\d{1,8}(\.\d{1,2})?$/;

function hasControlCharacter(value: string): boolean {
  for (let i = 0; i < value.length; i += 1) {
    const code = value.charCodeAt(i);
    if (code < 0x20 || code === 0x7f) {
      return true;
    }
  }
  return false;
}

function isTransactionType(value: string): value is TransactionType {
  return value === 'UPI' || value === 'CARD';
}

interface OutcomeBannerStyle {
  readonly containerClass: string;
  readonly iconClass: string;
  readonly headline: string;
  readonly description: string;
  readonly Icon: typeof CheckCircle2;
}

const OUTCOME_BANNER_BY_STATUS: Record<TransactionStatus, OutcomeBannerStyle> = {
  APPROVED: {
    containerClass: 'border-normal/40 bg-normal-soft text-normal',
    iconClass: 'text-normal',
    headline: 'Transaction approved',
    description: 'Screening completed within normal rule thresholds.',
    Icon: CheckCircle2,
  },
  FLAGGED: {
    containerClass: 'border-suspicious/40 bg-suspicious-soft text-suspicious',
    iconClass: 'text-suspicious',
    headline: 'Transaction flagged for review',
    description: 'Suspicious rule indicators were detected and an alert has been raised.',
    Icon: AlertTriangle,
  },
  BLOCKED: {
    containerClass: 'border-high-risk/40 bg-high-risk-soft text-high-risk',
    iconClass: 'text-high-risk',
    headline: 'Transaction blocked',
    description: 'High-risk rule indicators exceeded the blocking threshold.',
    Icon: ShieldAlert,
  },
};

export function ManualTransactionPanel() {
  const queryClient = useQueryClient();
  const { pushToast } = useToast();

  const [amount, setAmount] = useState<string>('');
  const [merchantName, setMerchantName] = useState<string>('');
  const [transactionType, setTransactionType] = useState<TransactionType>('UPI');
  const [selectedLocation, setSelectedLocation] = useState<string>('');
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [lastResult, setLastResult] = useState<CustomerTransactionDetailResponse | null>(null);

  const locationsQuery = useQuery({
    queryKey: queryKeys.reference.locations,
    queryFn: authApi.getLocations,
  });

  const profileQuery = useQuery({
    queryKey: queryKeys.customer.profile,
    queryFn: customerApi.getProfile,
  });

  const effectiveLocation = selectedLocation || profileQuery.data?.registeredLocation || '';

  const submitMutation = useMutation({
    mutationFn: (payload: ManualTransactionRequest) => customerApi.createManualTransaction(payload),
    onSuccess: (created) => {
      setLastResult(created);
      setFieldErrors({});
      setFormError(null);
      void queryClient.invalidateQueries({ queryKey: queryKeys.customer.overview });
      void queryClient.invalidateQueries({ queryKey: ['customer', 'transactions'] });
      void queryClient.invalidateQueries({ queryKey: ['customer', 'alerts'] });
      void queryClient.invalidateQueries({ queryKey: ['customer', 'notifications'] });

      if (created.status === 'APPROVED') {
        pushToast('success', `Simulated transaction approved (${formatInr(created.amount)}).`);
      } else if (created.status === 'FLAGGED') {
        pushToast('info', `Simulated transaction flagged (risk score ${created.riskScore}/100).`);
      } else {
        pushToast('error', `Simulated transaction blocked (risk score ${created.riskScore}/100).`);
      }
    },
    onError: (error: unknown) => {
      const apiError = parseApiError(error);
      const serverFields = { ...apiError.fieldErrors };
      if (Object.keys(serverFields).length > 0) {
        setFieldErrors(serverFields);
      }
      const message =
        apiError.code === 'PROCESSING_BUSY'
          ? 'Another transaction for your account is currently being processed. Please retry in a moment.'
          : apiError.problem.detail || apiError.message;
      setFormError(message);
      pushToast('error', message);
    },
  });

  const validate = (): Record<string, string> => {
    const errors: Record<string, string> = {};
    const trimmedAmount = amount.trim();
    const numericAmount = Number(trimmedAmount);

    if (!trimmedAmount) {
      errors.amount = 'Amount is required.';
    } else if (!AMOUNT_REGEX.test(trimmedAmount) || Number.isNaN(numericAmount)) {
      errors.amount = 'Enter a valid amount with up to 2 decimal places.';
    } else if (numericAmount < 0.01) {
      errors.amount = 'Amount must be at least ₹0.01.';
    } else if (numericAmount > 10_000_000) {
      errors.amount = 'Amount must not exceed ₹1,00,00,000.00.';
    }

    const trimmedMerchant = merchantName.trim();
    if (!trimmedMerchant) {
      errors.merchantName = 'Merchant name is required.';
    } else if (trimmedMerchant.length > 120) {
      errors.merchantName = 'Merchant name must be 120 characters or fewer.';
    } else if (hasControlCharacter(trimmedMerchant)) {
      errors.merchantName = 'Merchant name must not contain control characters.';
    }

    if (!isTransactionType(transactionType)) {
      errors.transactionType = 'Select a valid transaction type.';
    }

    if (!effectiveLocation) {
      errors.location = 'Please select a transaction location.';
    }

    return errors;
  };

  const handleSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setFormError(null);

    const errors = validate();
    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors);
      return;
    }

    setFieldErrors({});
    submitMutation.mutate({
      amount: Number(amount.trim()),
      merchantName: merchantName.trim(),
      transactionType,
      location: effectiveLocation,
    });
  };

  const handleReset = () => {
    setAmount('');
    setMerchantName('');
    setTransactionType('UPI');
    setSelectedLocation(profileQuery.data?.registeredLocation ?? '');
    setFieldErrors({});
    setFormError(null);
  };

  const locationOptions = (locationsQuery.data ?? []).map((city) => ({
    value: city,
    label: city,
  }));
  const isPending = submitMutation.isPending;
  const outcomeBanner = lastResult ? OUTCOME_BANNER_BY_STATUS[lastResult.status] : null;

  return (
    <div className="grid gap-6 lg:grid-cols-12">
      <div className="lg:col-span-7">
        <Card
          title="Manual simulated transaction"
          description="Submit an individual synthetic transaction to observe real-time fraud rule screening."
        >
          {formError && (
            <div
              role="alert"
              className="mb-4 flex items-start gap-2 rounded-base border border-high-risk/40 bg-high-risk-soft px-3 py-2.5 text-sm text-high-risk"
            >
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
              <span>{formError}</span>
            </div>
          )}

          <form onSubmit={handleSubmit} noValidate className="space-y-4">
            <Input
              label="Amount (INR)"
              name="amount"
              type="number"
              inputMode="decimal"
              step="0.01"
              min="0.01"
              max="10000000"
              placeholder="e.g., 1250.00"
              helperText="Enter an amount from ₹0.01 to ₹1,00,00,000.00 (up to 2 decimal places)."
              required
              value={amount}
              onChange={(e) => {
                setAmount(e.target.value);
                if (fieldErrors.amount) {
                  setFieldErrors((prev) => ({ ...prev, amount: '' }));
                }
              }}
              error={fieldErrors.amount || undefined}
              disabled={isPending}
            />

            <Input
              label="Merchant name"
              name="merchantName"
              type="text"
              maxLength={120}
              placeholder="e.g., Metro Mart"
              helperText="1 to 120 characters."
              required
              value={merchantName}
              onChange={(e) => {
                setMerchantName(e.target.value);
                if (fieldErrors.merchantName) {
                  setFieldErrors((prev) => ({ ...prev, merchantName: '' }));
                }
              }}
              error={fieldErrors.merchantName || undefined}
              disabled={isPending}
            />

            <div className="grid gap-4 sm:grid-cols-2">
              <Select
                label="Transaction type"
                name="transactionType"
                options={TRANSACTION_TYPE_OPTIONS}
                required
                value={transactionType}
                onChange={(e) => {
                  if (isTransactionType(e.target.value)) {
                    setTransactionType(e.target.value);
                  }
                  if (fieldErrors.transactionType) {
                    setFieldErrors((prev) => ({ ...prev, transactionType: '' }));
                  }
                }}
                error={fieldErrors.transactionType || undefined}
                disabled={isPending}
              />

              {locationsQuery.isLoading ? (
                <div className="space-y-1.5">
                  <span className="text-sm font-medium text-text">Location</span>
                  <Skeleton className="h-10 w-full" label="Loading allowed locations" />
                </div>
              ) : locationsQuery.isError ? (
                <ErrorState
                  title="Could not load locations"
                  message={parseApiError(locationsQuery.error).problem.detail}
                  onRetry={() => {
                    void locationsQuery.refetch();
                  }}
                />
              ) : (
                <Select
                  label="Location"
                  name="location"
                  placeholder="Select a city"
                  options={locationOptions}
                  helperText={
                    profileQuery.data?.registeredLocation
                      ? `Registered location: ${profileQuery.data.registeredLocation}`
                      : undefined
                  }
                  required
                  value={effectiveLocation}
                  onChange={(e) => {
                    setSelectedLocation(e.target.value);
                    if (fieldErrors.location) {
                      setFieldErrors((prev) => ({ ...prev, location: '' }));
                    }
                  }}
                  error={fieldErrors.location || undefined}
                  disabled={isPending}
                />
              )}
            </div>

            <div className="flex flex-wrap items-center gap-3 pt-2">
              <Button
                type="submit"
                loading={isPending}
                disabled={locationsQuery.isLoading || locationsQuery.isError}
                icon={<Send className="h-4 w-4" />}
              >
                Submit simulated transaction
              </Button>
              <Button
                type="button"
                variant="secondary"
                onClick={handleReset}
                disabled={isPending}
                icon={<RotateCcw className="h-4 w-4" />}
              >
                Reset
              </Button>
            </div>
          </form>
        </Card>
      </div>

      <div className="lg:col-span-5" aria-live="polite">
        <Card
          title="Screening result"
          description="Real-time decision and rule-based explanation for your latest submission."
        >
          {!lastResult || !outcomeBanner ? (
            <EmptyState
              icon={<CreditCard className="h-8 w-8" />}
              title="No transaction submitted yet"
              description="Fill out the manual form and submit a simulated transaction to inspect its status, risk score, classification, and triggered rule summaries."
            />
          ) : (
            <div className="space-y-5">
              <div
                className={`flex items-start gap-3 rounded-base border px-3.5 py-3 ${outcomeBanner.containerClass}`}
              >
                <outcomeBanner.Icon
                  className={`mt-0.5 h-5 w-5 shrink-0 ${outcomeBanner.iconClass}`}
                  aria-hidden="true"
                />
                <div className="space-y-0.5">
                  <p className="text-sm font-semibold">{outcomeBanner.headline}</p>
                  <p className="text-xs opacity-90">{outcomeBanner.description}</p>
                </div>
              </div>

              <div className="flex flex-wrap items-center justify-between gap-3 rounded-base border border-border bg-background px-4 py-3">
                <div className="flex flex-wrap items-center gap-2">
                  <StatusBadge status={lastResult.status} />
                  <RiskBadge classification={lastResult.riskClassification} />
                </div>
                <RiskScoreLabel score={lastResult.riskScore} />
              </div>

              <dl className="grid grid-cols-2 gap-3 text-sm">
                <div>
                  <dt className="text-xs font-medium text-text-muted">Amount</dt>
                  <dd className="tabular-money mt-0.5 font-semibold text-text">
                    {formatInr(lastResult.amount)}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs font-medium text-text-muted">Merchant</dt>
                  <dd className="mt-0.5 font-medium text-text">{lastResult.merchantName}</dd>
                </div>
                <div>
                  <dt className="text-xs font-medium text-text-muted">Type</dt>
                  <dd className="mt-0.5 text-text">{lastResult.transactionType}</dd>
                </div>
                <div>
                  <dt className="text-xs font-medium text-text-muted">Location</dt>
                  <dd className="mt-0.5 text-text">{lastResult.location}</dd>
                </div>
                <div className="col-span-2">
                  <dt className="text-xs font-medium text-text-muted">Timestamp</dt>
                  <dd className="mt-0.5 text-text">
                    {formatDateTime(lastResult.transactionTimestamp)}
                  </dd>
                </div>
              </dl>

              <div className="space-y-2 border-t border-border pt-4">
                <h3 className="text-xs font-semibold uppercase tracking-wide text-text-muted">
                  Rule summaries
                </h3>
                {lastResult.riskAssessment.triggeredRules.length === 0 ? (
                  <p className="flex items-center gap-2 rounded-base border border-border bg-background px-3 py-2.5 text-sm text-text-muted">
                    <ShieldCheck className="h-4 w-4 shrink-0 text-normal" aria-hidden="true" />
                    No detection rules were triggered for this transaction.
                  </p>
                ) : (
                  <ul className="space-y-2">
                    {lastResult.riskAssessment.triggeredRules.map((rule) => (
                      <li
                        key={rule.ruleCode}
                        className="rounded-base border border-border bg-background px-3 py-2.5"
                      >
                        <p className="text-sm font-semibold text-text">{rule.ruleName}</p>
                        <p className="mt-0.5 text-xs text-text-muted">{rule.customerSummary}</p>
                      </li>
                    ))}
                  </ul>
                )}
              </div>

              <div className="flex flex-wrap items-center gap-4 border-t border-border pt-3 text-sm">
                <Link
                  to="/customer/transactions"
                  className="font-medium text-primary hover:text-primary-hover hover:underline"
                >
                  View in My Transactions
                </Link>
                {lastResult.alertId && (
                  <Link
                    to="/customer/alerts"
                    className="font-medium text-primary hover:text-primary-hover hover:underline"
                  >
                    View alert
                  </Link>
                )}
              </div>
            </div>
          )}
        </Card>
      </div>
    </div>
  );
}
