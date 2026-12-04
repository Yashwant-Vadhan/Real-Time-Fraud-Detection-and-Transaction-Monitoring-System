import { AlertCircle, AlertTriangle, CheckCircle2, Info, X } from 'lucide-react';
import type { ToastItem, ToastTone } from './ToastContext';

export interface ToastProps {
  toast: ToastItem;
  onDismiss: (id: string) => void;
}

const TONE_CLASSES: Record<ToastTone, string> = {
  success: 'border-normal/30 bg-normal-soft text-normal',
  error: 'border-high-risk/30 bg-high-risk-soft text-high-risk',
  warning: 'border-suspicious/30 bg-suspicious-soft text-suspicious',
  info: 'border-info/30 bg-info-soft text-info',
};

function ToastIcon({ tone }: { tone: ToastTone }) {
  switch (tone) {
    case 'success':
      return <CheckCircle2 className="h-4 w-4 shrink-0" aria-hidden="true" />;
    case 'error':
      return <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />;
    case 'warning':
      return <AlertTriangle className="h-4 w-4 shrink-0" aria-hidden="true" />;
    case 'info':
      return <Info className="h-4 w-4 shrink-0" aria-hidden="true" />;
  }
}

export function Toast({ toast, onDismiss }: ToastProps) {
  return (
    <div
      role="status"
      className={[
        'toast-enter flex items-start gap-2.5 rounded-base border px-4 py-3 text-sm font-medium shadow-card',
        TONE_CLASSES[toast.tone],
      ].join(' ')}
    >
      <ToastIcon tone={toast.tone} />
      <p className="flex-1">{toast.message}</p>
      <button
        type="button"
        onClick={() => onDismiss(toast.id)}
        aria-label="Dismiss notification"
        className="rounded p-0.5 opacity-80 transition-opacity duration-150 hover:opacity-100"
      >
        <X className="h-4 w-4" aria-hidden="true" />
      </button>
    </div>
  );
}
