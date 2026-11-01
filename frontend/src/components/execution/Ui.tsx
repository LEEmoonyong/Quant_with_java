import type { CSSProperties, ReactNode } from 'react';

/**
 * 집행 콘솔 공용 조각.
 *
 * 파이썬 대시보드의 화면을 자바 앱의 디자인 토큰(`--surface`·`--border`·`--accent` …)으로
 * 다시 그린다. 한 곳에 모아 둔 이유는 패널이 여덟 개라 각자 스타일을 들고 있으면
 * 금방 어긋나기 때문이다.
 */

export function Card({
  title,
  sub,
  right,
  children,
  danger,
}: {
  title?: string;
  sub?: ReactNode;
  right?: ReactNode;
  children: ReactNode;
  danger?: boolean;
}) {
  return (
    <section
      style={{
        border: `1px solid ${danger ? 'var(--error)' : 'var(--border)'}`,
        borderRadius: 12,
        padding: 14,
        background: 'var(--surface)',
        display: 'flex',
        flexDirection: 'column',
        gap: 8,
      }}
    >
      {(title || right) && (
        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 8 }}>
          {title && <h2 style={{ fontSize: '1rem', fontWeight: 700, margin: 0 }}>{title}</h2>}
          {right}
        </div>
      )}
      {sub && <div style={subStyle}>{sub}</div>}
      {children}
    </section>
  );
}

export const subStyle: CSSProperties = {
  fontSize: '0.82rem',
  color: 'var(--text-muted)',
  lineHeight: 1.5,
};

export function Sub({ children }: { children: ReactNode }) {
  return <div style={subStyle}>{children}</div>;
}

export function Btn({
  children,
  onClick,
  disabled,
  tone = 'primary',
  type = 'button',
  title,
}: {
  children: ReactNode;
  onClick?: () => void;
  disabled?: boolean;
  tone?: 'primary' | 'plain' | 'danger';
  type?: 'button' | 'submit';
  title?: string;
}) {
  const bg =
    disabled ? 'var(--surface-hover)' : tone === 'primary' ? 'var(--accent)' : tone === 'danger' ? 'var(--error)' : 'var(--surface-hover)';
  const color = disabled ? 'var(--text-muted)' : tone === 'plain' ? 'inherit' : 'white';
  return (
    <button
      type={type}
      onClick={onClick}
      disabled={disabled}
      title={title}
      style={{
        padding: '7px 14px',
        borderRadius: 8,
        fontWeight: 600,
        fontSize: '0.85rem',
        background: bg,
        color,
        cursor: disabled ? 'not-allowed' : 'pointer',
        border: tone === 'plain' ? '1px solid var(--border)' : 'none',
        whiteSpace: 'nowrap',
      }}
    >
      {children}
    </button>
  );
}

export function Field({
  label,
  hint,
  children,
  width,
}: {
  label: string;
  hint?: string;
  children: ReactNode;
  width?: number | string;
}) {
  return (
    <label style={{ display: 'flex', flexDirection: 'column', gap: 3, fontSize: '0.8rem', width }}>
      <span style={{ color: 'var(--text-muted)' }}>{label}</span>
      {children}
      {hint && <span style={{ fontSize: '0.72rem', color: 'var(--text-muted)' }}>{hint}</span>}
    </label>
  );
}

export const inputStyle: CSSProperties = {
  padding: '6px 8px',
  borderRadius: 6,
  border: '1px solid var(--border)',
  background: 'var(--surface-hover)',
  color: 'inherit',
  fontSize: '0.85rem',
  width: '100%',
  boxSizing: 'border-box',
};

export function Pill({ tone, children }: { tone: 'ok' | 'warn' | 'bad' | 'muted'; children: ReactNode }) {
  const color =
    tone === 'ok' ? 'var(--success)' : tone === 'warn' ? 'var(--warning)' : tone === 'bad' ? 'var(--error)' : 'var(--text-muted)';
  return (
    <span
      style={{
        fontSize: '0.75rem',
        fontWeight: 700,
        color,
        border: `1px solid ${color}`,
        borderRadius: 999,
        padding: '1px 8px',
        whiteSpace: 'nowrap',
      }}
    >
      {children}
    </span>
  );
}

/**
 * 표. 열은 호출부가 정하고, 값 렌더링만 여기서 한다.
 *
 * 스키마는 집행기(파이썬)가 소유하므로 자바 쪽에서 열을 하드코딩하면 저쪽이 필드를
 * 하나 고칠 때 조용히 낡는다. 그래서 값이 없으면 `—` 로 두고 죽지 않게 한다.
 */
export function Table<T extends Record<string, unknown>>({
  columns,
  rows,
  empty = '없음',
}: {
  columns: Array<{ key: string; label: string; align?: 'left' | 'right'; render?: (row: T) => ReactNode }>;
  rows: T[];
  empty?: string;
}) {
  if (!rows || rows.length === 0) return <Sub>{empty}</Sub>;
  return (
    <div style={{ overflowX: 'auto' }}>
      <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '0.8rem' }}>
        <thead>
          <tr>
            {columns.map((c) => (
              <th
                key={c.key}
                style={{
                  textAlign: c.align ?? 'left',
                  padding: '4px 8px',
                  color: 'var(--text-muted)',
                  borderBottom: '1px solid var(--border)',
                  fontWeight: 600,
                  whiteSpace: 'nowrap',
                }}
              >
                {c.label}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {rows.map((row, i) => (
            <tr key={i}>
              {columns.map((c) => (
                <td
                  key={c.key}
                  style={{
                    textAlign: c.align ?? 'left',
                    padding: '4px 8px',
                    borderBottom: '1px solid var(--border)',
                    whiteSpace: 'nowrap',
                  }}
                >
                  {c.render ? c.render(row) : show(row[c.key])}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

export function show(v: unknown): string {
  if (v === null || v === undefined || v === '') return '—';
  if (typeof v === 'boolean') return v ? '예' : '아니오';
  if (Array.isArray(v)) return v.join(', ');
  if (typeof v === 'object') return JSON.stringify(v);
  return String(v);
}

export function num(v: unknown, digits = 2): string {
  const n = typeof v === 'number' ? v : Number(v);
  return Number.isFinite(n) ? n.toLocaleString(undefined, { maximumFractionDigits: digits }) : show(v);
}

/**
 * 손익 색. **한국 관행대로 이익이 빨강, 손실이 파랑이다.**
 * HTS 와 반대로 칠하면 사람이 손실을 이익으로 읽는다 — 파이썬 대시보드와 같은 규칙.
 */
export function Pnl({ value, suffix = '' }: { value: unknown; suffix?: string }) {
  const n = typeof value === 'number' ? value : Number(value);
  if (!Number.isFinite(n)) return <>{show(value)}</>;
  const color = n > 0 ? '#c02020' : n < 0 ? '#1a56c0' : 'inherit';
  return (
    <span style={{ color }}>
      {n > 0 ? '+' : ''}
      {num(n)}
      {suffix}
    </span>
  );
}

export function ErrorBox({ children }: { children: ReactNode }) {
  if (!children) return null;
  return (
    <div
      style={{
        padding: 10,
        borderRadius: 8,
        border: '1px solid var(--error)',
        color: 'var(--error)',
        fontSize: '0.82rem',
        whiteSpace: 'pre-wrap',
      }}
    >
      {children}
    </div>
  );
}

export const rowStyle: CSSProperties = { display: 'flex', gap: 8, flexWrap: 'wrap', alignItems: 'flex-end' };
