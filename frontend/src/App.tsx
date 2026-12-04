import { ShieldAlert } from 'lucide-react';
import { getApiBaseUrl } from './utils/env';

export function App() {
  const apiBase = getApiBaseUrl();

  return (
    <main className="flex min-h-screen items-center justify-center bg-[#F8FAFC] p-6 text-[#0F172A]">
      <section className="w-full max-w-lg rounded-xl border border-[#E2E8F0] bg-white p-8 shadow-sm">
        <div className="mb-4 flex items-center gap-3 text-[#1D4ED8]">
          <ShieldAlert className="h-6 w-6" aria-hidden="true" />
          <h1 className="text-xl font-semibold">
            Real-Time Fraud Detection &amp; Transaction Monitoring
          </h1>
        </div>
        <p className="text-sm text-[#475569]">
          Simulated transaction monitoring prototype. Rule-based risk scoring indicator — not a
          probability of fraud.
        </p>
        <p className="mt-4 text-xs text-[#475569]">
          API base:{' '}
          <code className="rounded bg-[#F8FAFC] px-1.5 py-0.5">
            {apiBase || '/api (Vite proxy)'}
          </code>
        </p>
      </section>
    </main>
  );
}
