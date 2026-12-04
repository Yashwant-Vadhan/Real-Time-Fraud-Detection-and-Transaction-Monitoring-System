import { createContext } from 'react';

export type ToastTone = 'success' | 'error' | 'warning' | 'info';

export interface ToastItem {
  readonly id: string;
  readonly tone: ToastTone;
  readonly message: string;
}

export interface ToastContextValue {
  readonly toasts: readonly ToastItem[];
  readonly pushToast: (tone: ToastTone, message: string) => void;
  readonly dismissToast: (id: string) => void;
}

export const ToastContext = createContext<ToastContextValue | null>(null);
