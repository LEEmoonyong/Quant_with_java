import { useMemo, useState } from 'react';
import {
  BarChart, Bar, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer, ReferenceLine, Cell,
} from 'recharts';
import type { TradeLogDto } from '../../types';

/**
 * 몬테카를로 강건성 분석.
 * 트레이드 수익률을 부트스트랩(복원추출)하여 수천 개의 가상 자산곡선을 생성,
 * 총수익률 / 최대낙폭(MDD)의 분포와 신뢰구간을 보여준다.
 * "이 성과가 운인가 실력인가", "최악의 경우 MDD는?"에 답한다.
 */
const SIM_COUNT = 2000;

function percentile(sorted: number[], p: number): number {
  if (sorted.length === 0) return 0;
  const idx = (sorted.length - 1) * p;
  const lo = Math.floor(idx);
  const hi = Math.ceil(idx);
  if (lo === hi) return sorted[lo];
  return sorted[lo] + (sorted[hi] - sorted[lo]) * (idx - lo);
}

// 단일 경로의 총수익률(%)과 MDD(%)
function simulatePath(returns: number[]): { totalReturn: number; mdd: number } {
  let equity = 1;
  let peak = 1;
  let maxDd = 0;
  const n = returns.length;
  for (let i = 0; i < n; i++) {
    const r = returns[Math.floor(Math.random() * n)]; // 복원추출
    equity *= 1 + r;
    if (equity > peak) peak = equity;
    const dd = (peak - equity) / peak;
    if (dd > maxDd) maxDd = dd;
  }
  return { totalReturn: (equity - 1) * 100, mdd: maxDd * 100 };
}

export function MonteCarloPanel({ tradeLogs, actualReturn, actualMdd }: {
  tradeLogs: TradeLogDto[];
  actualReturn: number;
  actualMdd: number;
}) {
  const [seed, setSeed] = useState(0); // 재실행 트리거
  const returns = useMemo(
    () => tradeLogs.map((t) => t.returnPercent / 100).filter((r) => Number.isFinite(r)),
    [tradeLogs]
  );

  const result = useMemo(() => {
    if (returns.length < 5) return null;
    const totals: number[] = [];
    const mdds: number[] = [];
    for (let s = 0; s < SIM_COUNT; s++) {
      const { totalReturn, mdd } = simulatePath(returns);
      totals.push(totalReturn);
      mdds.push(mdd);
    }
    totals.sort((a, b) => a - b);
    mdds.sort((a, b) => a - b);
    const profitProb = (totals.filter((t) => t > 0).length / totals.length) * 100;

    // 히스토그램 (총수익률)
    const min = totals[0];
    const max = totals[totals.length - 1];
    const bins = 30;
    const width = (max - min) / bins || 1;
    const hist = Array.from({ length: bins }, (_, i) => ({
      x: +(min + width * (i + 0.5)).toFixed(1),
      lo: min + width * i,
      hi: min + width * (i + 1),
      count: 0,
    }));
    for (const t of totals) {
      let bi = Math.floor((t - min) / width);
      if (bi >= bins) bi = bins - 1;
      if (bi < 0) bi = 0;
      hist[bi].count++;
    }

    return {
      totalP: { p5: percentile(totals, 0.05), p25: percentile(totals, 0.25), p50: percentile(totals, 0.5), p75: percentile(totals, 0.75), p95: percentile(totals, 0.95) },
      mddP: { p50: percentile(mdds, 0.5), p75: percentile(mdds, 0.75), p95: percentile(mdds, 0.95), p99: percentile(mdds, 0.99) },
      profitProb,
      hist,
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [returns, seed]);

  if (returns.length < 5) {
    return (
      <div>
        <h4 style={{ margin: '0 0 4px 0' }}>몬테카를로 강건성 분석</h4>
        <div style={{ color: 'var(--text-muted)', fontSize: '0.85rem' }}>
          시뮬레이션에는 최소 5건 이상의 거래가 필요합니다. (현재 {returns.length}건)
        </div>
      </div>
    );
  }
  if (!result) return null;

  const GREEN = 'var(--success, #22c55e)';
  const RED = 'var(--error, #ef4444)';
  const fmtPct = (v: number) => (v >= 0 ? '+' : '') + v.toFixed(1) + '%';

  return (
    <div>
      <div style={{ display: 'flex', alignItems: 'center', gap: 10, flexWrap: 'wrap', marginBottom: 4 }}>
        <h4 style={{ margin: 0 }}>몬테카를로 강건성 분석</h4>
        <span style={{ fontSize: '0.72rem', color: 'var(--text-muted)' }}>{SIM_COUNT.toLocaleString()}회 부트스트랩 · {returns.length}건 거래</span>
        <button
          onClick={() => setSeed((s) => s + 1)}
          style={{ marginLeft: 'auto', padding: '4px 10px', fontSize: '0.78rem', borderRadius: 6 }}
        >
          🎲 재시뮬레이션
        </button>
      </div>
      <p style={{ margin: '0 0 12px 0', fontSize: '0.78rem', color: 'var(--text-muted)' }}>
        거래 순서를 무작위로 재조합해 수천 개의 가상 시나리오를 만들어 결과의 분포를 추정합니다.
      </p>

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(150px, 1fr))', gap: 8, marginBottom: 14 }}>
        <Stat label="수익 확률" value={`${result.profitProb.toFixed(1)}%`} color={result.profitProb >= 50 ? GREEN : RED} />
        <Stat label="총수익 중앙값" value={fmtPct(result.totalP.p50)} color={result.totalP.p50 >= 0 ? GREEN : RED} />
        <Stat label="총수익 90% 구간" value={`${fmtPct(result.totalP.p5)} ~ ${fmtPct(result.totalP.p95)}`} small />
        <Stat label="예상 MDD (중앙값)" value={`-${result.mddP.p50.toFixed(1)}%`} color={RED} />
        <Stat label="MDD 최악 (95%)" value={`-${result.mddP.p95.toFixed(1)}%`} color={RED} hint="시뮬레이션의 95 퍼센타일 — 이보다 나쁠 확률 5%" />
      </div>

      <div style={{ background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, padding: '10px 8px 4px' }}>
        <div style={{ fontSize: '0.8rem', fontWeight: 600, marginBottom: 6, paddingLeft: 6 }}>총수익률 분포</div>
        <div style={{ width: '100%', height: 240 }}>
          <ResponsiveContainer>
            <BarChart data={result.hist} margin={{ top: 8, right: 12, left: 4, bottom: 8 }}>
              <CartesianGrid strokeDasharray="3 3" stroke="var(--border)" />
              <XAxis dataKey="x" stroke="var(--text-muted)" tick={{ fontSize: 10 }} tickFormatter={(v) => v + '%'} interval="preserveStartEnd" />
              <YAxis stroke="var(--text-muted)" tick={{ fontSize: 10 }} />
              <Tooltip
                contentStyle={{ background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, fontSize: '0.8rem' }}
                formatter={(val: number) => [`${val}회`, '시나리오']}
                labelFormatter={(l) => `${l}% 부근`}
              />
              <ReferenceLine x={result.totalP.p50} stroke="var(--accent)" strokeDasharray="4 2" label={{ value: '중앙값', fontSize: 10, fill: 'var(--accent)' }} />
              {Number.isFinite(actualReturn) && (
                <ReferenceLine x={+actualReturn.toFixed(1)} stroke="#f59e0b" strokeDasharray="4 2" label={{ value: '실제', fontSize: 10, fill: '#f59e0b', position: 'top' }} />
              )}
              <Bar dataKey="count" isAnimationActive={false}>
                {result.hist.map((h, i) => (
                  <Cell key={i} fill={h.x >= 0 ? GREEN : RED} fillOpacity={0.55} />
                ))}
              </Bar>
            </BarChart>
          </ResponsiveContainer>
        </div>
        <div style={{ fontSize: '0.72rem', color: 'var(--text-muted)', padding: '4px 6px 0' }}>
          실제 백테스트: 총수익 {fmtPct(actualReturn)} · MDD -{Math.abs(actualMdd).toFixed(1)}%
        </div>
      </div>
    </div>
  );
}

function Stat({ label, value, color, hint, small }: { label: string; value: string; color?: string; hint?: string; small?: boolean }) {
  return (
    <div title={hint} style={{ display: 'flex', flexDirection: 'column', gap: 2, padding: '8px 12px', borderRadius: 8, background: 'var(--surface)', border: '1px solid var(--border)' }}>
      <span style={{ fontSize: '0.7rem', color: 'var(--text-muted)' }}>{label}</span>
      <span style={{ fontSize: small ? '0.85rem' : '1.05rem', fontWeight: 700, color: color ?? 'inherit', fontFamily: 'var(--font-mono)' }}>{value}</span>
    </div>
  );
}
