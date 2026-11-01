import { useMemo, useState } from 'react';
import {
  LineChart, Line, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer, Legend,
} from 'recharts';
import type { ModelBacktestResponseDto } from '../../types';

type Result = ModelBacktestResponseDto;

const CATEGORY_LABEL: Record<string, string> = {
  EQUITY: '주식',
  BOND: '채권',
  ALTERNATIVE: '대체',
  CASH: '현금',
};

const CATEGORY_COLOR: Record<string, string> = {
  EQUITY: '#3b82f6',
  BOND: '#22c55e',
  ALTERNATIVE: '#fbbf24',
  CASH: '#94a3b8',
  PENDING_CASH: '#f59e0b',
};

interface Props {
  result: Result;
}

/**
 * 카테고리(주식/채권/대체/현금)의 일자별 합계를 라인 차트로 표시.
 * + 카테고리 내 holding 별 누적 라인을 같이 보여줄 수 있게 카테고리 선택 토글 제공.
 */
export function CategoryBreakdown({ result }: Props) {
  const [view, setView] = useState<'CATEGORIES' | 'EQUITY' | 'BOND' | 'ALTERNATIVE' | 'CASH'>('CATEGORIES');

  const aggregated = useMemo(() => {
    const n = result.timestamps.length;
    const equity = new Array<number>(n).fill(0);
    const bond = new Array<number>(n).fill(0);
    const alt = new Array<number>(n).fill(0);
    const cash = new Array<number>(n).fill(0);
    const pending = new Array<number>(n).fill(0);
    for (const h of result.holdingsOverTime) {
      const dst =
        h.category === 'EQUITY_STRATEGY' || h.category === 'EQUITY_SYMBOL' ? equity :
        h.category === 'BOND' ? bond :
        h.category === 'ALTERNATIVE' ? alt :
        h.category === 'CASH' ? cash :
        h.category === 'PENDING_CASH' ? pending : null;
      if (!dst) continue;
      for (let i = 0; i < n && i < h.values.length; i++) dst[i] += h.values[i] ?? 0;
    }
    return { equity, bond, alt, cash, pending };
  }, [result]);

  const filteredHoldings = useMemo(() => {
    if (view === 'CATEGORIES') return [];
    return result.holdingsOverTime.filter((h) => {
      if (view === 'EQUITY') return h.category === 'EQUITY_STRATEGY' || h.category === 'EQUITY_SYMBOL' || h.category === 'PENDING_CASH';
      if (view === 'BOND') return h.category === 'BOND';
      if (view === 'ALTERNATIVE') return h.category === 'ALTERNATIVE';
      if (view === 'CASH') return h.category === 'CASH';
      return false;
    });
  }, [result, view]);

  const chartData = useMemo(() => {
    if (view === 'CATEGORIES') {
      return result.timestamps.map((t, i) => ({
        timestamp: t,
        주식: aggregated.equity[i] + aggregated.pending[i],
        채권: aggregated.bond[i],
        대체: aggregated.alt[i],
        현금: aggregated.cash[i],
      }));
    }
    return result.timestamps.map((t, i) => {
      const row: Record<string, number | string> = { timestamp: t };
      for (const h of filteredHoldings) row[h.displayName] = h.values[i] ?? 0;
      return row;
    });
  }, [result, view, aggregated, filteredHoldings]);

  const fmtMoney = (v: number) => v.toLocaleString('ko-KR', { maximumFractionDigits: 0 });

  // 색상 팔레트 (holding 라인용)
  const palette = ['#3b82f6', '#22c55e', '#fbbf24', '#a855f7', '#06b6d4', '#ec4899', '#f97316', '#84cc16', '#14b8a6', '#6366f1'];

  // 카테고리별 시장 변동 수익률 (전체 기간, 자본 이동 영향 제거)
  // 각 카테고리에 속한 holding들의 marketReturnIndex를 "현재 카테고리 내 비중"으로 가중평균
  const categorySummary = useMemo(() => {
    const last = result.timestamps.length - 1;
    if (last < 0) return null;

    // 리밸런싱 주기별 시장수익률을 (1+r) 곱셈으로 누적 → 전체 기간 시장 수익률
    const periods = result.rebalancePeriods ?? [];
    const compound = (rets: number[]) => {
      let acc = 1;
      for (const r of rets) acc *= 1 + r / 100;
      return (acc - 1) * 100;
    };
    const equityRet = compound(periods.map((p) => p.categoryReturns.equityReturnPct));
    const bondRet = compound(periods.map((p) => p.categoryReturns.bondReturnPct));
    const altRet = compound(periods.map((p) => p.categoryReturns.alternativeReturnPct));
    const cashRet = compound(periods.map((p) => p.categoryReturns.cashReturnPct));

    return {
      equity: { end: aggregated.equity[last] + aggregated.pending[last], ret: equityRet },
      bond: { end: aggregated.bond[last], ret: bondRet },
      alt: { end: aggregated.alt[last], ret: altRet },
      cash: { end: aggregated.cash[last], ret: cashRet },
    };
  }, [aggregated, result.timestamps.length, result.rebalancePeriods]);

  return (
    <div style={{ background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, padding: 12 }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 8, flexWrap: 'wrap', gap: 8 }}>
        <h5 style={{ margin: 0, fontSize: '0.9rem' }}>자산군 / 종목 상세 분석</h5>
        <div style={{ display: 'flex', gap: 4, flexWrap: 'wrap' }}>
          {(['CATEGORIES', 'EQUITY', 'BOND', 'ALTERNATIVE', 'CASH'] as const).map((v) => (
            <button
              key={v}
              onClick={() => setView(v)}
              style={{
                padding: '4px 10px',
                background: view === v ? 'var(--accent)' : 'var(--surface-hover)',
                color: view === v ? 'white' : 'var(--text)',
                border: '1px solid var(--border)',
                borderRadius: 4,
                fontSize: '0.75rem',
                cursor: 'pointer',
              }}
            >
              {v === 'CATEGORIES' ? '전체 카테고리' : CATEGORY_LABEL[v] ?? v}
            </button>
          ))}
        </div>
      </div>

      {view === 'CATEGORIES' && categorySummary && (
        <>
          <div style={{
            display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(140px, 1fr))',
            gap: 8, marginBottom: 6,
          }}>
            <SummaryCard label="주식 시장 수익률" value={categorySummary.equity.ret} amount={categorySummary.equity.end} color={CATEGORY_COLOR.EQUITY} />
            <SummaryCard label="채권 시장 수익률" value={categorySummary.bond.ret} amount={categorySummary.bond.end} color={CATEGORY_COLOR.BOND} />
            <SummaryCard label="대체 시장 수익률" value={categorySummary.alt.ret} amount={categorySummary.alt.end} color={CATEGORY_COLOR.ALTERNATIVE} />
            <SummaryCard label="현금 시장 수익률" value={categorySummary.cash.ret} amount={categorySummary.cash.end} color={CATEGORY_COLOR.CASH} />
          </div>
          <div style={{ fontSize: '0.7rem', color: 'var(--text-muted)', marginBottom: 10 }}>
            시장 수익률은 리밸런싱 사이 구간 수익률을 누적한 값입니다 (자본 이동 효과 제외). 카드 하단의 평가액은 현재 보유 KRW 환산액입니다.
          </div>
        </>
      )}

      <div style={{ width: '100%', height: 320 }}>
        <ResponsiveContainer>
          <LineChart data={chartData} margin={{ top: 5, right: 10, left: 10, bottom: 5 }}>
            <CartesianGrid strokeDasharray="3 3" stroke="var(--border)" />
            <XAxis dataKey="timestamp" stroke="var(--text-muted)" tick={{ fontSize: 10 }} interval="preserveStartEnd" />
            <YAxis stroke="var(--text-muted)" tick={{ fontSize: 11 }} tickFormatter={(v) => (v / 1_000_000).toFixed(1) + 'M'} />
            <Tooltip
              contentStyle={{ background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, fontSize: '0.8rem' }}
              formatter={(val: number) => fmtMoney(val) + '원'}
            />
            <Legend wrapperStyle={{ fontSize: '0.75rem' }} />
            {view === 'CATEGORIES' ? (
              <>
                <Line type="monotone" dataKey="주식" stroke={CATEGORY_COLOR.EQUITY} strokeWidth={2} dot={false} isAnimationActive={false} />
                <Line type="monotone" dataKey="채권" stroke={CATEGORY_COLOR.BOND} strokeWidth={2} dot={false} isAnimationActive={false} />
                <Line type="monotone" dataKey="대체" stroke={CATEGORY_COLOR.ALTERNATIVE} strokeWidth={2} dot={false} isAnimationActive={false} />
                <Line type="monotone" dataKey="현금" stroke={CATEGORY_COLOR.CASH} strokeWidth={2} dot={false} isAnimationActive={false} />
              </>
            ) : (
              filteredHoldings.map((h, i) => (
                <Line key={h.holdingId} type="monotone" dataKey={h.displayName}
                  stroke={h.category === 'PENDING_CASH' ? CATEGORY_COLOR.PENDING_CASH : palette[i % palette.length]}
                  strokeWidth={2} dot={false} isAnimationActive={false}
                  strokeDasharray={h.category === 'PENDING_CASH' ? '4 4' : undefined}
                />
              ))
            )}
          </LineChart>
        </ResponsiveContainer>
      </div>

      {view !== 'CATEGORIES' && filteredHoldings.length > 0 && (
        <>
          <div style={{ fontSize: '0.7rem', color: 'var(--text-muted)', marginTop: 6 }}>
            라인은 일자별 KRW 평가액(자본 이동 포함, 리밸런싱 시 계단 발생). 표의 "시장 수익률"은 시장 변동만 누적한 값입니다.
          </div>
          <HoldingTable holdings={filteredHoldings} />
        </>
      )}
    </div>
  );
}

function HoldingTable({ holdings }: { holdings: Result['holdingsOverTime'] }) {
  const fmtMoney = (v: number) => v.toLocaleString('ko-KR', { maximumFractionDigits: 0 });
  return (
    <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '0.8rem', marginTop: 12 }}>
      <thead>
        <tr style={{ borderBottom: '1px solid var(--border)' }}>
          <th style={{ padding: '6px 8px', textAlign: 'left' }}>종목</th>
          <th style={{ padding: '6px 8px', textAlign: 'right' }}>시작 평가</th>
          <th style={{ padding: '6px 8px', textAlign: 'right' }}>최종 평가</th>
          <th style={{ padding: '6px 8px', textAlign: 'right' }}>시장 수익률</th>
        </tr>
      </thead>
      <tbody>
        {holdings.map((h) => {
          const start = h.values.find((v) => v > 0) ?? 0;
          const end = h.values[h.values.length - 1] ?? 0;
          // 시장 수익률 = marketReturnIndex 마지막 / 시작 인덱스 비율 - 1 (리밸런싱 영향 없음)
          const mri = h.marketReturnIndex ?? [];
          const first = mri.find((v) => v > 0) ?? 1;
          const lastMri = mri[mri.length - 1] ?? 1;
          const marketRet = first > 0 ? (lastMri / first - 1) * 100 : 0;
          return (
            <tr key={h.holdingId} style={{ borderBottom: '1px solid var(--border)' }}>
              <td style={{ padding: '6px 8px' }}>{h.displayName}</td>
              <td style={{ padding: '6px 8px', textAlign: 'right', fontFamily: 'var(--font-mono)' }}>{fmtMoney(start)}원</td>
              <td style={{ padding: '6px 8px', textAlign: 'right', fontFamily: 'var(--font-mono)' }}>{fmtMoney(end)}원</td>
              <td style={{
                padding: '6px 8px', textAlign: 'right', fontFamily: 'var(--font-mono)',
                color: marketRet >= 0 ? 'var(--success, #22c55e)' : 'var(--error, #ef4444)',
              }}>
                {(marketRet >= 0 ? '+' : '') + marketRet.toFixed(2)}%
              </td>
            </tr>
          );
        })}
      </tbody>
    </table>
  );
}

function SummaryCard({ label, value, amount, color }: { label: string; value: number; amount: number; color: string }) {
  const sign = value >= 0 ? '+' : '';
  return (
    <div style={{
      background: 'var(--surface-hover)', border: '1px solid var(--border)',
      borderLeft: `3px solid ${color}`, borderRadius: 6, padding: '6px 10px',
    }}>
      <div style={{ fontSize: '0.7rem', color: 'var(--text-muted)' }}>{label}</div>
      <div style={{
        fontWeight: 600, fontFamily: 'var(--font-mono)',
        color: value >= 0 ? 'var(--success, #22c55e)' : 'var(--error, #ef4444)',
      }}>{sign}{value.toFixed(2)}%</div>
      <div style={{ fontSize: '0.7rem', color: 'var(--text-muted)', fontFamily: 'var(--font-mono)' }}>
        {amount.toLocaleString('ko-KR', { maximumFractionDigits: 0 })}원
      </div>
    </div>
  );
}
