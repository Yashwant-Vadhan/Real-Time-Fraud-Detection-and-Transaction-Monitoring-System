import { useQuery } from '@tanstack/react-query';
import { Calendar, Mail, MapPin, ShieldCheck, User } from 'lucide-react';
import { customerApi, parseApiError, queryKeys } from '../../api';
import { Card, EmptyState, ErrorState, Skeleton } from '../../components/ui';
import { formatDate } from '../../utils/format';

export function ProfilePage() {
  const { data, isLoading, isError, error, refetch } = useQuery({
    queryKey: queryKeys.customer.profile,
    queryFn: customerApi.getProfile,
  });

  if (isLoading) {
    return (
      <div className="space-y-6">
        <header>
          <h1 className="text-xl font-semibold text-text">My Profile</h1>
          <p className="mt-1 text-sm text-text-muted">
            Your registered customer account details (read-only).
          </p>
        </header>
        <Card title="Account information">
          <div className="grid gap-4 sm:grid-cols-2">
            <Skeleton className="h-14 w-full" label="Loading profile name" />
            <Skeleton className="h-14 w-full" />
            <Skeleton className="h-14 w-full" />
            <Skeleton className="h-14 w-full" />
          </div>
        </Card>
      </div>
    );
  }

  if (isError) {
    return (
      <div className="space-y-6">
        <header>
          <h1 className="text-xl font-semibold text-text">My Profile</h1>
          <p className="mt-1 text-sm text-text-muted">
            Your registered customer account details (read-only).
          </p>
        </header>
        <ErrorState
          title="Unable to load profile"
          message={parseApiError(error).message}
          onRetry={() => void refetch()}
        />
      </div>
    );
  }

  if (!data) {
    return (
      <div className="space-y-6">
        <header>
          <h1 className="text-xl font-semibold text-text">My Profile</h1>
        </header>
        <EmptyState
          title="Profile unavailable"
          description="No customer profile record was returned for your account."
        />
      </div>
    );
  }

  const fields = [
    {
      label: 'Full name',
      value: data.name,
      Icon: User,
    },
    {
      label: 'Email address',
      value: data.email,
      Icon: Mail,
    },
    {
      label: 'Registered location',
      value: data.registeredLocation,
      Icon: MapPin,
    },
    {
      label: 'Member since',
      value: formatDate(data.memberSince),
      Icon: Calendar,
    },
  ];

  return (
    <div className="space-y-6">
      <header>
        <h1 className="text-xl font-semibold text-text">My Profile</h1>
        <p className="mt-1 text-sm text-text-muted">
          Your registered customer account details (read-only).
        </p>
      </header>

      <Card
        title="Account information"
        description="Registered location is used by the rule-based location check during transaction screening."
        footer={
          <p className="flex items-center gap-2 text-xs text-text-muted">
            <ShieldCheck className="h-4 w-4 text-info" aria-hidden="true" />
            Profile fields are read-only for simulated customer accounts.
          </p>
        }
      >
        <dl className="grid gap-4 sm:grid-cols-2">
          {fields.map((field) => (
            <div
              key={field.label}
              className="rounded-base border border-border bg-background px-4 py-3"
            >
              <dt className="flex items-center gap-2 text-xs font-medium uppercase tracking-wide text-text-muted">
                <field.Icon className="h-3.5 w-3.5" aria-hidden="true" />
                {field.label}
              </dt>
              <dd className="mt-1 text-sm font-semibold text-text">{field.value}</dd>
            </div>
          ))}
        </dl>
      </Card>
    </div>
  );
}
