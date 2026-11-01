import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react';

type ToastKind = 'info' | 'success' | 'warning' | 'error';
interface Toast {
  id: number;
  message: string;
  kind: ToastKind;
  duration: number;
}

interface ToastCtx {
  push: (message: string, opts?: { kind?: ToastKind; duration?: number }) => void;
  success: (message: string, duration?: number) => void;
  error: (message: string, duration?: number) => void;
  warning: (message: string, duration?: number) => void;
  info: (message: string, duration?: number) => void;
}

const ToastContext = createContext<ToastCtx | null>(null);

let _id = 0;

export function ToastProvider({ children }: { children: ReactNode }) {
  const [toasts, setToasts] = useState<Toast[]>([]);

  const remove = useCallback((id: number) => {
    setToasts((prev) => prev.filter((t) => t.id !== id));
  }, []);

  const push = useCallback(
    (message: string, opts?: { kind?: ToastKind; duration?: number }) => {
      const t: Toast = {
        id: ++_id,
        message,
        kind: opts?.kind ?? 'info',
        duration: opts?.duration ?? 3500,
      };
      setToasts((prev) => [...prev, t]);
    },
    []
  );

  const value: ToastCtx = {
    push,
    success: (m, d) => push(m, { kind: 'success', duration: d }),
    error: (m, d) => push(m, { kind: 'error', duration: d }),
    warning: (m, d) => push(m, { kind: 'warning', duration: d }),
    info: (m, d) => push(m, { kind: 'info', duration: d }),
  };

  return (
    <ToastContext.Provider value={value}>
      {children}
      <div className="fixed top-4 right-4 z-[9999] flex flex-col gap-2 pointer-events-none">
        {toasts.map((t) => (
          <ToastItem key={t.id} toast={t} onClose={() => remove(t.id)} />
        ))}
      </div>
    </ToastContext.Provider>
  );
}

function ToastItem({ toast, onClose }: { toast: Toast; onClose: () => void }) {
  useEffect(() => {
    const id = window.setTimeout(onClose, toast.duration);
    return () => window.clearTimeout(id);
  }, [toast.duration, onClose]);

  const colorMap: Record<ToastKind, string> = {
    info: 'border-l-accent',
    success: 'border-l-success',
    warning: 'border-l-warning',
    error: 'border-l-error',
  };
  const iconMap: Record<ToastKind, string> = {
    info: 'ℹ',
    success: '✓',
    warning: '⚠',
    error: '✕',
  };

  return (
    <div
      className={`pointer-events-auto min-w-[280px] max-w-[420px] rounded-lg border border-border bg-surface px-4 py-3 shadow-lift animate-slide-up border-l-4 ${colorMap[toast.kind]}`}
    >
      <div className="flex items-start gap-2.5">
        <span className="text-base leading-6 select-none">{iconMap[toast.kind]}</span>
        <div className="flex-1 text-sm leading-6 text-text whitespace-pre-line">{toast.message}</div>
        <button
          onClick={onClose}
          className="text-text-muted hover:text-text text-xs px-1 py-0 bg-transparent border-0"
          aria-label="닫기"
        >
          ✕
        </button>
      </div>
    </div>
  );
}

export function useToast() {
  const ctx = useContext(ToastContext);
  if (!ctx) throw new Error('useToast must be used within ToastProvider');
  return ctx;
}
