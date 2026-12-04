import { useMutation, useQuery } from '@tanstack/react-query';
import { AlertCircle, UserPlus } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { authApi, parseApiError, queryKeys } from '../../api';
import { Button, ErrorState, Input, Select, Skeleton } from '../../components/ui';
import { useToast } from '../../hooks/useToast';
import type { RegisterRequest } from '../../types';

const PASSWORD_HELPER =
  'At least 8 characters, including at least one letter and one digit (max 72 bytes).';

export function RegisterPage() {
  const navigate = useNavigate();
  const { pushToast } = useToast();

  const [name, setName] = useState<string>('');
  const [email, setEmail] = useState<string>('');
  const [password, setPassword] = useState<string>('');
  const [registeredLocation, setRegisteredLocation] = useState<string>('');
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [formError, setFormError] = useState<string | null>(null);

  const locationsQuery = useQuery({
    queryKey: queryKeys.reference.locations,
    queryFn: authApi.getLocations,
  });

  const registerMutation = useMutation({
    mutationFn: (payload: RegisterRequest) => authApi.register(payload),
    onSuccess: (created) => {
      pushToast('success', 'Account created successfully. Please sign in.');
      navigate('/login', { replace: true, state: { registeredEmail: created.email } });
    },
    onError: (error: unknown) => {
      const apiError = parseApiError(error);
      const serverFields = { ...apiError.fieldErrors };
      if (apiError.code === 'EMAIL_ALREADY_REGISTERED' && !serverFields.email) {
        serverFields.email = apiError.problem.detail || 'This email is already registered.';
      }
      if (Object.keys(serverFields).length > 0) {
        setFieldErrors(serverFields);
      }
      setFormError(apiError.problem.detail || apiError.message);
      pushToast('error', apiError.problem.detail || 'Registration failed.');
    },
  });

  const validate = (): Record<string, string> => {
    const errors: Record<string, string> = {};
    const trimmedName = name.trim();
    const trimmedEmail = email.trim();

    if (!trimmedName) {
      errors.name = 'Full name is required.';
    } else if (trimmedName.length < 2 || trimmedName.length > 100) {
      errors.name = 'Name must be between 2 and 100 characters.';
    }

    if (!trimmedEmail) {
      errors.email = 'Email is required.';
    } else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmedEmail)) {
      errors.email = 'Enter a valid email address.';
    }

    const passwordByteLength = new TextEncoder().encode(password).length;
    if (!password) {
      errors.password = 'Password is required.';
    } else if (
      password.length < 8 ||
      !/[A-Za-z]/.test(password) ||
      !/\d/.test(password) ||
      passwordByteLength > 72
    ) {
      errors.password = PASSWORD_HELPER;
    }

    if (!registeredLocation) {
      errors.registeredLocation = 'Please select your registered location.';
    }

    return errors;
  };

  const handleSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setFormError(null);

    const clientErrors = validate();
    if (Object.keys(clientErrors).length > 0) {
      setFieldErrors(clientErrors);
      return;
    }

    setFieldErrors({});
    registerMutation.mutate({
      name: name.trim(),
      email: email.trim(),
      password,
      registeredLocation,
    });
  };

  const isPending = registerMutation.isPending;
  const locationOptions = (locationsQuery.data ?? []).map((city) => ({
    value: city,
    label: city,
  }));

  return (
    <div className="space-y-6">
      <div>
        <h2 className="text-lg font-semibold text-text">Create customer account</h2>
        <p className="mt-1 text-sm text-text-muted">
          Register to simulate transactions and review personal fraud alerts.
        </p>
      </div>

      {formError && (
        <div
          role="alert"
          className="flex items-start gap-2 rounded-base border border-high-risk/40 bg-high-risk-soft px-3 py-2.5 text-sm text-high-risk"
        >
          <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
          <span>{formError}</span>
        </div>
      )}

      <form onSubmit={handleSubmit} noValidate className="space-y-4">
        <Input
          label="Full name"
          name="name"
          type="text"
          autoComplete="name"
          placeholder="Asha R"
          required
          value={name}
          onChange={(e) => {
            setName(e.target.value);
            if (fieldErrors.name) {
              setFieldErrors((prev) => ({ ...prev, name: '' }));
            }
          }}
          error={fieldErrors.name || undefined}
          disabled={isPending}
        />

        <Input
          label="Email address"
          name="email"
          type="email"
          autoComplete="email"
          placeholder="asha@example.com"
          required
          value={email}
          onChange={(e) => {
            setEmail(e.target.value);
            if (fieldErrors.email) {
              setFieldErrors((prev) => ({ ...prev, email: '' }));
            }
          }}
          error={fieldErrors.email || undefined}
          disabled={isPending}
        />

        <Input
          label="Password"
          name="password"
          type="password"
          autoComplete="new-password"
          placeholder="Create a strong password"
          helperText={PASSWORD_HELPER}
          required
          value={password}
          onChange={(e) => {
            setPassword(e.target.value);
            if (fieldErrors.password) {
              setFieldErrors((prev) => ({ ...prev, password: '' }));
            }
          }}
          error={fieldErrors.password || undefined}
          disabled={isPending}
        />

        {locationsQuery.isLoading ? (
          <div className="space-y-1.5">
            <span className="text-sm font-medium text-text">Registered location</span>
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
            label="Registered location"
            name="registeredLocation"
            placeholder="Select your primary city"
            options={locationOptions}
            helperText="Used as your familiar baseline location for simulated transactions."
            required
            value={registeredLocation}
            onChange={(e) => {
              setRegisteredLocation(e.target.value);
              if (fieldErrors.registeredLocation) {
                setFieldErrors((prev) => ({ ...prev, registeredLocation: '' }));
              }
            }}
            error={fieldErrors.registeredLocation || undefined}
            disabled={isPending}
          />
        )}

        <Button
          type="submit"
          loading={isPending}
          disabled={locationsQuery.isLoading || locationsQuery.isError}
          icon={<UserPlus className="h-4 w-4" />}
          className="w-full"
        >
          Create account
        </Button>
      </form>

      <p className="text-center text-sm text-text-muted">
        Already have an account?{' '}
        <Link
          to="/login"
          className="font-medium text-primary hover:text-primary-hover hover:underline"
        >
          Sign in
        </Link>
      </p>
    </div>
  );
}
