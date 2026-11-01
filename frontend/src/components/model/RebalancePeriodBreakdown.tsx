import { useState } from 'react';
import {
  BarChart, Bar, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer, Legend, Cell,
} from 'recharts';
import type { ModelBacktestResponseDto } from '../../types';

interface Props {
  result: ModelBacktestResponseDto;
}

const CAT_COLORS = {
  total: '#6366f1',
  equity: '#3b82f6',
  bond: '#22c55e',
  alternative: '#fbbf24',
  cash: '#94a3b8',
};

/**
 * 리밸런싱 주기별 구간 수익률 분석:
 * - 전체 모델 + 카테고리별 수익률 막대 차트
 * - 상세 테이블 (시작/종료 + 각 자산 평가액)
 */
export function RebalancePeriodBreakdown({ result }: Props) {
  const periods = result.rebalancePeriods ?? [];
  const [metric, setMetric] = useState<'total' | 'equity' | 'bond' | 'alternative' | 'cash'>('total');

  if (periods.length === 0) {
    return (
      <div style={{
        background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, padding: 12,
        fontSize: '0.85rem', color: 'var(--text-muted)',
      }}>
        리밸런싱 구간 데이터가 없습니다. (단일 구간이거나 리밸런싱이 발생하지 않음)
      </div>
    );
  }

  const fmtMoney = (v: number) => v.toLocaleString('ko-KR', { maximumFractionDigits: 0 });
  const fmtPct = (v: number) => (v >= 0 ? '+' : '') + v.toFixed(2) + '%';

  const chartData = periods.map((p) => ({
    label: `#${p.periodIndex + 1}\n${p.startDate.slice(2)} ~ ${p.endDate.slice(5)}`,
    total: p.totalReturnPct,
    equity: p.categoryReturns.equityReturnPct,
    bond: p.categoryReturns.bondReturnPct,
    alternative: p.categoryReturns.alternativeReturnPct,
    cash: p.categoryReturns.cashReturnPct,
  }));

  const metricMeta = {
    total: { label: '모델 전체', color: CAT_COLORS.total },
    equity: { label: '주식', color: CAT_COLORS.equity },
    bond: { label: '채권', color: CAT_COLORS.bond },
    alternative: { label: '대체', color: CAT_COLORS.alternative },
    cash: { label: '현금', color: CAT_COLORS.cash },
  };

  return (
    <div style={{ background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, padding: 12 }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 8, flexWrap: 'wrap', gap: 8 }}>
        <h5 style={{ margin: 0, fontSize: '0.9rem' }}>리밸런싱 주기별 수익률 ({periods.length}개 구간)</h5>
        <div style={{ display: 'flex', gap: 4, flexWrap: 'wrap' }}>
          {(Object.keys(metricMeta) as Array<keyof typeof metricMeta>).map((k) => (
            <button
              key={k}
              onClick={() => setMetric(k)}
              style={{
                padding: '4px 10px',
                background: metric === k ? metricMeta[k].color : 'var(--surface-hover)',
                color: metric === k ? 'white' : 'var(--text)',
                border: '1px solid var(--border)',
                borderRadius: 4,
                fontSize: '0.75rem',
                cursor: 'pointer',
              }}
            >
              {metricMeta[k].label}
            </button>
          ))}
        </div>
      </div>

      <div style={{ width: '100%', height: 240 }}>
        <ResponsiveContainer>
          <BarChart data={chartData} margin={{ top: 5, right: 10, left: 10, bottom: 25 }}>
            <CartesianGrid strokeDasharray="3 3" stroke="var(--border)" />
            <XAxis dataKey="label" stroke="var(--text-muted)" tick={{ fontSize: 9 }} interval={0} />
            <YAxis stroke="var(--text-muted)" tick={{ fontSize: 11 }} tickFormatter={(v) => v.toFixed(1) + '%'} />
            <Tooltip
              contentStyle={{ background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, fontSize: '0.8rem' }}
              formatter={(val: number) => fmtPct(val)}
            />
            <Legend wrapperStyle={{ fontSize: '0.75rem' }} />
            <Bar dataKey={metric} name={metricMeta[metric].label} fill={metricMeta[metric].color}>
              {chartData.map((d, i) => (
                <Cell key={i} fill={d[metric] >= 0 ? metricMeta[metric].color : '#ef4444'} />
              ))}
            </Bar>
          </BarChart>
        </ResponsiveContainer>
      </div>

      <div style={{ overflowX: 'auto', marginTop: 12 }}>
        <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '0.78rem', minWidth: 760 }}>
          <thead>
            <tr style={{ borderBottom: '2px solid var(--border)', background: 'var(--surface-hover)' }}>
              <th style={{ padding: '6px 8px', textAlign: 'left' }}>구간</th>
              <th style={{ padding: '6px 8px', textAlign: 'left' }}>기간</th>
              <th style={{ padding: '6px 8px', textAlign: 'right' }}>전체 시작</th>
              <th style={{ padding: '6px 8px', textAlign: 'right' }}>전체 종료</th>
              <th style={{ padding: '6px 8px', textAlign: 'right' }}>모델 수익률</th>
              <th style={{ padding: '6px 8px', textAlign: 'right', color: CAT_COLORS.equity }}>주식</th>
              <th style={{ padding: '6px 8px', textAlign: 'right', color: CAT_COLORS.bond }}>채권</th>
              <th style={{ padding: '6px 8px', textAlign: 'right', color: CAT_COLORS.alternative }}>대체</th>
              <th style={{ padding: '6px 8px', textAlign: 'right', color: CAT_COLORS.cash }}>현금</th>
            </tr>
          </thead>
          <tbody>
            {periods.map((p) => {
              const cr = p.categoryReturns;
              const pctCell = (v: number) => (
                <td style={{
                  padding: '6px 8px', textAlign: 'right', fontFamily: 'var(--font-mono)',
                  color: v >= 0 ? 'var(--success, #22c55e)' : 'var(--error, #ef4444)',
                }}>{fmtPct(v)}</td>
              );
              return (
                <tr key={p.periodIndex} style={{ borderBottom: '1px solid var(--border)' }}>
                  <td style={{ padding: '6px 8px', fontWeight: 600 }}>#{p.periodIndex + 1}</td>
                  <td style={{ padding: '6px 8px', fontSize: '0.72rem', color: 'var(--text-muted)' }}>
                    {p.startDate} ~ {p.endDate}
                  </td>
                  <td style={{ padding: '6px 8px', textAlign: 'right', fontFamily: 'var(--font-mono)' }}>{fmtMoney(p.startTotal)}</td>
                  <td style={{ padding: '6px 8px', textAlign: 'right', fontFamily: 'var(--font-mono)' }}>{fmtMoney(p.endTotal)}</td>
                  {pctCell(p.totalReturnPct)}
                  {pctCell(cr.equityReturnPct)}
                  {pctCell(cr.bondReturnPct)}
                  {pctCell(cr.alternativeReturnPct)}
                  {pctCell(cr.cashReturnPct)}
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
      <div style={{ marginTop: 6, fontSize: '0.7rem', color: 'var(--text-muted)' }}>
        주식 수익률은 '주식 매수 대기 현금'을 포함합니다. 구간이 0이면 해당 자산에 자본이 배분되지 않은 상태입니다.
      </div>
    </div>
  );
}
