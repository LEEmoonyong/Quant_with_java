import { createContext, useCallback, useContext, useState, type ReactNode } from 'react';

interface ConfirmOptions {
  title?: string;
  message: string;
  confirmLabel?: string;
  cancelLabel?: string;
  danger?: boolean;
}

interface ConfirmCtx {
  confirm: (opts: ConfirmOptions) => Promise<boolean>;
}

const ConfirmContext = createContext<ConfirmCtx | null>(null);

export function ConfirmProvider({ children }: { children: ReactNode }) {
  const [state, setState] = useState<{
    open: boolean;
    opts: ConfirmOptions;
    resolve?: (v: boolean) => void;
  }>({ open: false, opts: { message: '' } });

  const confirm = useCallback((opts: ConfirmOptions) => {
    return new Promise<boolean>((resolve) => {
      setState({ open: true, opts, resolve });
    });
  }, []);

  const close = (result: boolean) => {
    state.resolve?.(result);
    setState({ open: false, opts: { message: '' } });
  };

  return (
    <ConfirmContext.Provider value={{ confirm }}>
      {children}
      {state.open && (
        <div
          className="fixed inset-0 z-[9998] flex items-center justify-center bg-black/50 backdrop-blur-sm animate-fade-in"
          onClick={() => close(false)}
        >
          <div
            className="bg-surface border border-border rounded-xl shadow-lift max-w-[420px] w-[90%] p-5 animate-slide-up"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="text-base font-semibold mb-2">
              {state.opts.title ?? '확인'}
            </div>
            <div className="text-sm text-text whitespace-pre-line mb-5">
              {state.opts.message}
            </div>
            <div className="flex justify-end gap-2">
              <button
                onClick={() => close(false)}
                className="px-3 py-1.5 text-sm bg-surface-hover hover:bg-surface border border-border rounded-md"
              >
                {state.opts.cancelLabel ?? '취소'}
              </button>
              <button
                onClick={() => close(true)}
                className={`px-3 py-1.5 text-sm rounded-md text-white ${
                  state.opts.danger
                    ? 'bg-error hover:opacity-90'
                    : 'bg-accent hover:opacity-90'
                }`}
              >
                {state.opts.confirmLabel ?? '확인'}
              </button>
            </div>
          </div>
        </div>
      )}
    </ConfirmContext.Provider>
  );
}

export function useConfirm() {
  const ctx = useContext(ConfirmContext);
  if (!ctx) throw new Error('useConfirm must be used within ConfirmProvider');
  return ctx;
}
