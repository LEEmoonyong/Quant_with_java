import { useMemo, useState } from 'react';
import type { BacktestResponseDto } from '../../types';

interface Props {
  results: BacktestResponseDto[];
}

type MetricKey =
  | 'totalReturn'
  | 'cagrPct'
  | 'sharpeRatio'
  | 'sortinoRatio'
  | 'calmarRatio'
  | 'maxDrawdown'
  | 'winRate'
  | 'tradeCount'
  | 'payoffRatio'
  | 'expectancy'
  | 'exposurePct'
  | 'avgHoldingPeriodDays';

interface MetricDef {
  key: MetricKey;
  label: string;
  better: 'higher' | 'lower';
  format: (v: number | null | undefined) => string;
  /** 값 추출. 없으면 null 반환 */
  get: (r: BacktestResponseDto) => number | null;
}

const METRICS: MetricDef[] = [
  { key: 'totalReturn', label: '수익률', better: 'higher', format: pct, get: (r) => num(r.totalReturn) },
  { key: 'cagrPct', label: 'CAGR', better: 'higher', format: pct, get: (r) => num(r.extendedMetrics?.cagrPct) },
  { key: 'sharpeRatio', label: 'Sharpe', better: 'higher', format: num2, get: (r) => num(r.sharpeRatio) },
  { key: 'sortinoRatio', label: 'Sortino', better: 'higher', format: num2, get: (r) => num(r.extendedMetrics?.sortinoRatio) },
  { key: 'calmarRatio', label: 'Calmar', better: 'higher', format: num2, get: (r) => num(r.extendedMetrics?.calmarRatio) },
  { key: 'maxDrawdown', label: 'MDD', better: 'lower', format: pct, get: (r) => num(r.maxDrawdown) },
  { key: 'winRate', label: '승률', better: 'higher', format: pct, get: (r) => num(r.winRate) },
  { key: 'tradeCount', label: '거래수', better: 'higher', format: int, get: (r) => num(r.tradeCount) },
  { key: 'payoffRatio', label: '손익비', better: 'higher', format: num2, get: (r) => num(r.extendedMetrics?.payoffRatio) },
  { key: 'expectancy', label: '기대값', better: 'higher', format: num2, get: (r) => num(r.extendedMetrics?.expectancy) },
  { key: 'exposurePct', label: '노출', better: 'higher', format: pct, get: (r) => num(r.extendedMetrics?.exposurePct) },
  { key: 'avgHoldingPeriodDays', label: '평균보유(일)', better: 'higher', format: num1, get: (r) => num(r.extendedMetrics?.avgHoldingPeriodDays) },
];

function num(v: number | null | undefined): number | null {
  return typeof v === 'number' && Number.isFinite(v) ? v : null;
}
function pct(v: number | null | undefined): string {
  return v == null ? '-' : `${v.toFixed(2)}%`;
}
function num1(v: number | null | undefined): string {
  return v == null ? '-' : v.toFixed(1);
}
function num2(v: number | null | undefined): string {
  return v == null ? '-' : v.toFixed(2);
}
function int(v: number | null | undefined): string {
  return v == null ? '-' : String(Math.round(v));
}

export function StrategyCompareTable({ results }: Props) {
  const [sortKey, setSortKey] = useState<MetricKey>('totalReturn');
  const [sortAsc, setSortAsc] = useState(false);

  const bestWorst = useMemo(() => {
    const map: Record<MetricKey, { best?: number; worst?: number }> = {} as Record<MetricKey, { best?: number; worst?: number }>;
    for (const m of METRICS) {
      const vals = results.map(m.get).filter((v): v is number => v != null);
      if (vals.length < 2) { map[m.key] = {}; continue; }
      const sorted = [...vals].sort((a, b) => a - b);
      map[m.key] = m.better === 'higher'
        ? { best: sorted[sorted.length - 1], worst: sorted[0] }
        : { best: sorted[0], worst: sorted[sorted.length - 1] };
    }
    return map;
  }, [results]);

  const sortedResults = useMemo(() => {
    const def = METRICS.find((m) => m.key === sortKey);
    if (!def) return results;
    return [...results].sort((a, b) => {
      const va = def.get(a);
      const vb = def.get(b);
      if (va == null && vb == null) return 0;
      if (va == null) return 1;
      if (vb == null) return -1;
      return sortAsc ? va - vb : vb - va;
    });
  }, [results, sortKey, sortAsc]);

  const toggleSort = (key: MetricKey) => {
    if (sortKey === key) {
      setSortAsc((v) => !v);
    } else {
      setSortKey(key);
      const def = METRICS.find((m) => m.key === key);
      setSortAsc(def?.better === 'lower');
    }
  };

  return (
    <div style={{ overflowX: 'auto', width: '100%' }}>
      <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '0.85rem' }}>
        <thead>
          <tr style={{ background: 'var(--surface-hover)', borderBottom: '1px solid var(--border)' }}>
            <th style={{ ...thStyle, textAlign: 'left', minWidth: 180, position: 'sticky', left: 0, background: 'var(--surface-hover)', zIndex: 1 }}>전략</th>
            <th style={{ ...thStyle, minWidth: 110 }}>데이터</th>
            {METRICS.map((m) => (
              <th
                key={m.key}
                onClick={() => toggleSort(m.key)}
                style={{ ...thStyle, cursor: 'pointer', whiteSpace: 'nowrap', userSelect: 'none' }}
                title={`${m.label} 기준 정렬 (${m.better === 'higher' ? '높을수록 좋음' : '낮을수록 좋음'})`}
              >
                {m.label}
                {sortKey === m.key && (sortAsc ? ' ▲' : ' ▼')}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {sortedResults.map((r) => (
            <tr key={r.strategyName} style={{ borderBottom: '1px solid var(--border)' }}>
              <td style={{ ...tdStyle, textAlign: 'left', fontWeight: 600, position: 'sticky', left: 0, background: 'var(--surface)', zIndex: 1 }}>
                {r.strategyName}
              </td>
              <td style={{ ...tdStyle, fontSize: '0.75rem', color: 'var(--text-muted)' }}>
                {r.marketContext ? (
                  <>
                    <div>{r.marketContext.symbol}</div>
                    <div>{r.marketContext.timeframe} · {r.marketContext.dataSource}</div>
                  </>
                ) : '-'}
              </td>
              {METRICS.map((m) => {
                const v = m.get(r);
                const bw = bestWorst[m.key];
                const isBest = v != null && bw?.best != null && v === bw.best && bw.best !== bw.worst;
                const isWorst = v != null && bw?.worst != null && v === bw.worst && bw.best !== bw.worst;
                return (
                  <td
                    key={m.key}
                    style={{
                      ...tdStyle,
                      color: isBest ? 'var(--success)' : isWorst ? 'var(--error)' : 'inherit',
                      fontWeight: isBest || isWorst ? 700 : 400,
                      whiteSpace: 'nowrap',
                    }}
                  >
                    {m.format(v)}
                    {isBest && ' ★'}
                  </td>
                );
              })}
            </tr>
          ))}
        </tbody>
      </table>
      <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', marginTop: 6 }}>
        ★ = 컬럼별 최우수 · 헤더 클릭으로 정렬 토글
      </div>
    </div>
  );
}

const thStyle: React.CSSProperties = {
  padding: '8px 10px',
  textAlign: 'right',
  fontSize: '0.8rem',
  fontWeight: 600,
};
const tdStyle: React.CSSProperties = {
  padding: '8px 10px',
  textAlign: 'right',
};
