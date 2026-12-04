import { ShieldAlert } from 'lucide-react';
import { getApiBaseUrl } from './utils/env';

export function App() {
  const apiBase = getApiBaseUrl();

  return (
    <main className="flex min-h-screen items-center justify-center bg-background p-6 text-text">
      <section className="w-full max-w-lg rounded-card border border-border bg-surface p-8 shadow-card">
        <div className="mb-4 flex items-center gap-3 text-primary">
          <ShieldAlert className="h-6 w-6" aria-hidden="true" />
          <h1 className="text-lg font-semibold">
            Real-Time Fraud Detection &amp; Transaction Monitoring
          </h1>
        </div>
        <p className="text-sm text-text-muted">
          Simulated transaction monitoring prototype. Rule-based risk scoring indicator — not a
          probability of fraud.
        </p>
        <p className="mt-4 text-xs text-text-muted">
          API base:{' '}
          <code className="rounded bg-background px-1.5 py-0.5">
            {apiBase || '/api (Vite proxy)'}
          </code>
        </p>
      </section>
    </main>
  );
}
