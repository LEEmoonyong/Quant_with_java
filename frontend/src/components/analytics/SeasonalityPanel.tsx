import { useMemo } from 'react';
import {
  BarChart, Bar, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer, ReferenceLine, Cell,
} from 'recharts';
import type { EquityPointDto, TradeLogDto } from '../../types';

/**
 * 계절성 / 패턴 분석.
 * - 요일별 평균 수익 (자산곡선 일간수익 기반)
 * - 월별(month-of-year) 평균 수익
 * - 보유기간(bars) 분포 (거래 로그)
 * - 연승/연패 스트릭 통계
 */
const DOW_LABELS = ['일', '월', '화', '수', '목', '금', '토'];
const MONTH_LABELS = ['1월', '2월', '3월', '4월', '5월', '6월', '7월', '8월', '9월', '10월', '11월', '12월'];

export function SeasonalityPanel({ equityCurvePoints, tradeLogs }: {
  equityCurvePoints?: EquityPointDto[] | null;
  tradeLogs?: TradeLogDto[] | null;
}) {
  // 일간 수익률 시리즈
  const dailyReturns = useMemo(() => {
    const pts = equityCurvePoints ?? [];
    const out: Array<{ date: Date; ret: number }> = [];
    for (let i = 1; i < pts.length; i++) {
      const prev = pts[i - 1].equity;
      const cur = pts[i].equity;
      if (prev > 0) {
        const d = new Date(pts[i].timestamp);
        if (!isNaN(d.getTime())) out.push({ date: d, ret: (cur / prev - 1) * 100 });
      }
    }
    return out;
  }, [equityCurvePoints]);

  const byDow = useMemo(() => {
    const sums = new Array(7).fill(0);
    const counts = new Array(7).fill(0);
    for (const { date, ret } of dailyReturns) {
      const w = date.getDay();
      sums[w] += ret; counts[w]++;
    }
    return [1, 2, 3, 4, 5].map((w) => ({
      label: DOW_LABELS[w],
      avg: counts[w] ? +(sums[w] / counts[w]).toFixed(3) : 0,
      n: counts[w],
    }));
  }, [dailyReturns]);

  const byMonth = useMemo(() => {
    const sums = new Array(12).fill(0);
    const counts = new Array(12).fill(0);
    for (const { date, ret } of dailyReturns) {
      const m = date.getMonth();
      sums[m] += ret; counts[m]++;
    }
    return MONTH_LABELS.map((label, m) => ({
      label,
      // 월 누적 평균 일수익 → 월 단위로 합산한 추정 (일수익 합)
      sum: counts[m] ? +sums[m].toFixed(2) : 0,
      n: counts[m],
    }));
  }, [dailyReturns]);

  const holding = useMemo(() => {
    const logs = tradeLogs ?? [];
    if (logs.length === 0) return null;
    const bars = logs.map((t) => t.barsHeld).filter((b) => b >= 0);
    if (bars.length === 0) return null;
    const max = Math.max(...bars);
    const bins = Math.min(20, max + 1);
    const width = Math.max(1, Math.ceil((max + 1) / bins));
    const hist: Array<{ label: string; count: number }> = [];
    for (let i = 0; i < bins; i++) {
      const lo = i * width;
      const hi = lo + width - 1;
      hist.push({ label: width === 1 ? `${lo}` : `${lo}-${hi}`, count: 0 });
    }
    for (const b of bars) {
      let idx = Math.floor(b / width);
      if (idx >= bins) idx = bins - 1;
      hist[idx].count++;
    }
    const avg = bars.reduce((a, b) => a + b, 0) / bars.length;
    return { hist, avg, max, min: Math.min(...bars) };
  }, [tradeLogs]);

  const streaks = useMemo(() => {
    const logs = (tradeLogs ?? []).slice().sort((a, b) => (a.exitTime > b.exitTime ? 1 : -1));
    if (logs.length === 0) return null;
    let maxWin = 0, maxLoss = 0, curWin = 0, curLoss = 0;
    for (const t of logs) {
      if (t.netPnl >= 0) { curWin++; curLoss = 0; if (curWin > maxWin) maxWin = curWin; }
      else { curLoss++; curWin = 0; if (curLoss > maxLoss) maxLoss = curLoss; }
    }
    const last = logs[logs.length - 1];
    const currentType = last.netPnl >= 0 ? 'win' : 'loss';
    const current = currentType === 'win' ? curWin : curLoss;
    return { maxWin, maxLoss, current, currentType };
  }, [tradeLogs]);

  const hasDaily = dailyReturns.length > 0;
  const GREEN = 'var(--success, #22c55e)';
  const RED = 'var(--error, #ef4444)';
  const tip = { background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, fontSize: '0.8rem' };

  return (
    <div>
      <h4 style={{ margin: '0 0 12px 0' }}>계절성 · 패턴 분석</h4>

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(280px, 1fr))', gap: 12 }}>
        {hasDaily && (
          <Panel title="요일별 평균 일수익" subtitle="자산곡선 일간 수익률의 요일 평균">
            <div style={{ width: '100%', height: 200 }}>
              <ResponsiveContainer>
                <BarChart data={byDow} margin={{ top: 8, right: 10, left: 4, bottom: 4 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke="var(--border)" />
                  <XAxis dataKey="label" stroke="var(--text-muted)" tick={{ fontSize: 11 }} />
                  <YAxis stroke="var(--text-muted)" tick={{ fontSize: 10 }} tickFormatter={(v) => v + '%'} />
                  <Tooltip contentStyle={tip} formatter={(v: number) => [`${v}%`, '평균']} />
                  <ReferenceLine y={0} stroke="var(--text-muted)" />
                  <Bar dataKey="avg" isAnimationActive={false}>
                    {byDow.map((d, i) => <Cell key={i} fill={d.avg >= 0 ? GREEN : RED} fillOpacity={0.6} />)}
                  </Bar>
                </BarChart>
              </ResponsiveContainer>
            </div>
          </Panel>
        )}

        {hasDaily && (
          <Panel title="월별 누적 수익 기여" subtitle="month-of-year 별 일수익 합">
            <div style={{ width: '100%', height: 200 }}>
              <ResponsiveContainer>
                <BarChart data={byMonth} margin={{ top: 8, right: 10, left: 4, bottom: 4 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke="var(--border)" />
                  <XAxis dataKey="label" stroke="var(--text-muted)" tick={{ fontSize: 9 }} interval={0} />
                  <YAxis stroke="var(--text-muted)" tick={{ fontSize: 10 }} tickFormatter={(v) => v + '%'} />
                  <Tooltip contentStyle={tip} formatter={(v: number) => [`${v}%`, '합계']} />
                  <ReferenceLine y={0} stroke="var(--text-muted)" />
                  <Bar dataKey="sum" isAnimationActive={false}>
                    {byMonth.map((d, i) => <Cell key={i} fill={d.sum >= 0 ? GREEN : RED} fillOpacity={0.6} />)}
                  </Bar>
                </BarChart>
              </ResponsiveContainer>
            </div>
          </Panel>
        )}

        {holding && (
          <Panel title="보유기간 분포" subtitle={`평균 ${holding.avg.toFixed(1)} bars · 범위 ${holding.min}~${holding.max}`}>
            <div style={{ width: '100%', height: 200 }}>
              <ResponsiveContainer>
                <BarChart data={holding.hist} margin={{ top: 8, right: 10, left: 4, bottom: 4 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke="var(--border)" />
                  <XAxis dataKey="label" stroke="var(--text-muted)" tick={{ fontSize: 9 }} interval="preserveStartEnd" />
                  <YAxis stroke="var(--text-muted)" tick={{ fontSize: 10 }} />
                  <Tooltip contentStyle={tip} formatter={(v: number) => [`${v}건`, '거래']} labelFormatter={(l) => `${l} bars`} />
                  <Bar dataKey="count" fill="var(--accent)" fillOpacity={0.7} isAnimationActive={false} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          </Panel>
        )}

        {streaks && (
          <Panel title="연승 / 연패 스트릭" subtitle="청산 시점 순 정렬 기준">
            <div style={{ display: 'flex', flexDirection: 'column', gap: 10, padding: '8px 4px' }}>
              <StreakBar label="최대 연승" value={streaks.maxWin} color={GREEN} max={Math.max(streaks.maxWin, streaks.maxLoss)} />
              <StreakBar label="최대 연패" value={streaks.maxLoss} color={RED} max={Math.max(streaks.maxWin, streaks.maxLoss)} />
              <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)', marginTop: 4 }}>
                현재: {' '}
                <strong style={{ color: streaks.currentType === 'win' ? GREEN : RED }}>
                  {streaks.current}연{streaks.currentType === 'win' ? '승' : '패'}
                </strong>
              </div>
            </div>
          </Panel>
        )}
      </div>

      {!hasDaily && !holding && !streaks && (
        <div style={{ color: 'var(--text-muted)', fontSize: '0.85rem' }}>분석할 데이터가 부족합니다.</div>
      )}
    </div>
  );
}

function Panel({ title, subtitle, children }: { title: string; subtitle?: string; children: React.ReactNode }) {
  return (
    <div style={{ background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, padding: '10px 8px 4px' }}>
      <div style={{ fontSize: '0.82rem', fontWeight: 600, paddingLeft: 6 }}>{title}</div>
      {subtitle && <div style={{ fontSize: '0.7rem', color: 'var(--text-muted)', marginBottom: 6, paddingLeft: 6 }}>{subtitle}</div>}
      {children}
    </div>
  );
}

function StreakBar({ label, value, color, max }: { label: string; value: number; color: string; max: number }) {
  const pct = max > 0 ? (value / max) * 100 : 0;
  return (
    <div>
      <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: '0.78rem', marginBottom: 3 }}>
        <span style={{ color: 'var(--text-muted)' }}>{label}</span>
        <strong style={{ fontFamily: 'var(--font-mono)', color }}>{value}회</strong>
      </div>
      <div style={{ height: 8, borderRadius: 4, background: 'var(--surface-hover)', overflow: 'hidden' }}>
        <div style={{ width: `${pct}%`, height: '100%', background: color, borderRadius: 4 }} />
      </div>
    </div>
  );
}
