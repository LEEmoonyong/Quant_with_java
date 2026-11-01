import type { ExtendedMetricsDto } from '../types';

interface Props {
  extended: ExtendedMetricsDto;
}

function formatCurrency(n: number): string {
  if (!Number.isFinite(n)) return '-';
  return n.toLocaleString('ko-KR', { maximumFractionDigits: 0, minimumFractionDigits: 0 });
}

function Metric({ label, value, color }: { label: string; value: string; color?: string }) {
  return (
    <div>
      <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', marginBottom: 2 }}>{label}</div>
      <div style={{ fontSize: '0.95rem', fontWeight: 600, color: color || 'inherit' }}>{value}</div>
    </div>
  );
}

export function ExtendedMetricsCard({ extended }: Props) {
  const safeNumber = (v: unknown): number | null => {
    if (typeof v === 'number') return Number.isFinite(v) ? v : null;
    const n = Number(v);
    return Number.isFinite(n) ? n : null;
  };

  const safeFixed = (v: unknown, digits: number): string => {
    const n = safeNumber(v);
    return n == null ? '-' : n.toFixed(digits);
  };

  const safePct = (v: unknown, digits: number): string => `${safeFixed(v, digits)}%`;

  return (
    <div
      className="card"
      style={{
        display: 'grid',
        gridTemplateColumns: 'repeat(auto-fill, minmax(120px, 1fr))',
        gap: '1rem',
      }}
    >
      <Metric label="CAGR" value={safePct(extended.cagrPct, 2)} color="var(--accent)" />
      <Metric label="Sortino" value={safeFixed(extended.sortinoRatio, 2)} />
      <Metric label="Calmar" value={safeFixed(extended.calmarRatio, 2)} />
      <Metric label="기대수익" value={safeFixed(extended.expectancy, 2)} />
      <Metric label="평균 승" value={formatCurrency(extended.averageWin)} color="var(--success)" />
      <Metric label="평균 패" value={formatCurrency(extended.averageLoss)} color="var(--error)" />
      {extended.averageWinPct != null && (
        <Metric label="평균 승%" value={safePct(extended.averageWinPct, 2)} color="var(--success)" />
      )}
      {extended.averageLossPct != null && (
        <Metric label="평균 패%" value={safePct(extended.averageLossPct, 2)} color="var(--error)" />
      )}
      <Metric label="페이오프" value={safeFixed(extended.payoffRatio, 2)} />
      <Metric label="회복계수" value={safeFixed(extended.recoveryFactor, 2)} />
      <Metric label="노출률" value={safePct(extended.exposurePct, 1)} />
      <Metric label="평균보유일" value={`${safeFixed(extended.avgHoldingPeriodDays, 1)}일`} />
    </div>
  );
}
