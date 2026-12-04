import { AlertCircle, LogIn } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { parseApiError } from '../../api';
import { Button, Input } from '../../components/ui';
import { useAuth } from '../../hooks/useAuth';
import { useToast } from '../../hooks/useToast';

interface LoginLocationState {
  readonly registeredEmail?: string;
}

function readRegisteredEmail(state: unknown): string {
  if (
    typeof state === 'object' &&
    state !== null &&
    'registeredEmail' in state &&
    typeof (state as LoginLocationState).registeredEmail === 'string'
  ) {
    return (state as LoginLocationState).registeredEmail ?? '';
  }
  return '';
}

export function LoginPage() {
  const navigate = useNavigate();
  const location = useLocation();
  const { login } = useAuth();
  const { pushToast } = useToast();

  const [email, setEmail] = useState<string>(() => readRegisteredEmail(location.state));
  const [password, setPassword] = useState<string>('');
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [isSubmitting, setIsSubmitting] = useState<boolean>(false);

  const validate = (): Record<string, string> => {
    const errors: Record<string, string> = {};
    const trimmedEmail = email.trim();
    if (!trimmedEmail) {
      errors.email = 'Email is required.';
    } else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmedEmail)) {
      errors.email = 'Enter a valid email address.';
    }
    if (!password) {
      errors.password = 'Password is required.';
    }
    return errors;
  };

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setFormError(null);

    const clientErrors = validate();
    if (Object.keys(clientErrors).length > 0) {
      setFieldErrors(clientErrors);
      return;
    }

    setFieldErrors({});
    setIsSubmitting(true);
    try {
      const me = await login({ email: email.trim(), password });
      pushToast('success', `Signed in as ${me.name}.`);
      navigate(me.role === 'ADMIN' ? '/admin' : '/customer', { replace: true });
    } catch (error: unknown) {
      const apiError = parseApiError(error);
      const serverFields = apiError.fieldErrors;
      if (Object.keys(serverFields).length > 0) {
        setFieldErrors(serverFields);
      }
      setFormError(apiError.problem.detail || apiError.message);
      pushToast('error', apiError.problem.detail || 'Sign in failed.');
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h2 className="text-lg font-semibold text-text">Sign in</h2>
        <p className="mt-1 text-sm text-text-muted">
          Enter your credentials to access your monitoring dashboard.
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
          label="Email address"
          name="email"
          type="email"
          autoComplete="email"
          placeholder="you@example.com"
          required
          value={email}
          onChange={(e) => {
            setEmail(e.target.value);
            if (fieldErrors.email) {
              setFieldErrors((prev) => ({ ...prev, email: '' }));
            }
          }}
          error={fieldErrors.email || undefined}
          disabled={isSubmitting}
        />

        <Input
          label="Password"
          name="password"
          type="password"
          autoComplete="current-password"
          placeholder="Enter your password"
          required
          value={password}
          onChange={(e) => {
            setPassword(e.target.value);
            if (fieldErrors.password) {
              setFieldErrors((prev) => ({ ...prev, password: '' }));
            }
          }}
          error={fieldErrors.password || undefined}
          disabled={isSubmitting}
        />

        <Button
          type="submit"
          loading={isSubmitting}
          icon={<LogIn className="h-4 w-4" />}
          className="w-full"
        >
          Sign in
        </Button>
      </form>

      <p className="text-center text-sm text-text-muted">
        New customer?{' '}
        <Link
          to="/register"
          className="font-medium text-primary hover:text-primary-hover hover:underline"
        >
          Create a customer account
        </Link>
      </p>
    </div>
  );
}
