import { useState } from 'react';
import {
  LineChart, Line, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer, Legend, ReferenceLine,
} from 'recharts';
import { api } from '../../api';
import type { PortfolioModel } from '../../hooks/useModelStore';
import type { ModelBacktestResponseDto } from '../../types';
import { CategoryBreakdown } from './CategoryBreakdown';
import { RebalancePeriodBreakdown } from './RebalancePeriodBreakdown';

interface Props {
  model: PortfolioModel;
}

const BENCHMARK_OPTIONS = [
  { symbol: 'SPY', label: 'S&P 500 (SPY)' },
  { symbol: 'QQQ', label: 'NASDAQ 100 (QQQ)' },
  { symbol: 'VTI', label: 'Total Market (VTI)' },
  { symbol: 'AGG', label: 'Aggregate Bond (AGG)' },
  { symbol: 'TLT', label: '20+ Year Treasury (TLT)' },
];

function formatDate(d: Date) {
  return d.toISOString().slice(0, 10);
}

export function ModelBacktestRunner({ model }: Props) {
  const today = formatDate(new Date());
  const oneYearAgo = formatDate(new Date(Date.now() - 365 * 24 * 60 * 60 * 1000));

  const [startDate, setStartDate] = useState(oneYearAgo);
  const [endDate, setEndDate] = useState(today);
  const [timeframe, setTimeframe] = useState('D1');
  const [initialCapital, setInitialCapital] = useState(10_000_000);
  const [benchmarkSymbol, setBenchmarkSymbol] = useState('SPY');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [result, setResult] = useState<ModelBacktestResponseDto | null>(null);

  const validateModel = (): string | null => {
    const assetSum = model.equityPct + model.bondPct + model.alternativePct + model.cashPct;
    if (Math.abs(assetSum - 100) > 0.5) return `자산군 비중 합이 100%가 아닙니다 (현재 ${assetSum.toFixed(1)}%)`;
    const check = (label: string, list: { weightPctWithinCategory: number }[]) => {
      if (list.length === 0) return null;
      const s = list.reduce((a, h) => a + h.weightPctWithinCategory, 0);
      if (Math.abs(s - 100) > 0.5) return `${label} 카테고리 내 비중 합이 100%가 아닙니다 (현재 ${s.toFixed(1)}%)`;
      return null;
    };
    return (
      check('주식', model.equityHoldings)
      || check('채권', model.bondHoldings)
      || check('대체 자산', model.alternativeHoldings)
      || check('현금', model.cashHoldings)
    );
  };

  const run = async () => {
    const validationErr = validateModel();
    if (validationErr) {
      setError(validationErr);
      return;
    }
    if (new Date(startDate) > new Date(endDate)) {
      setError('시작일이 종료일보다 늦습니다.');
      return;
    }
    setLoading(true);
    setError(null);
    setResult(null);
    try {
      const res = await api.runModelBacktest({
        modelName: model.name,
        equityPct: model.equityPct,
        bondPct: model.bondPct,
        alternativePct: model.alternativePct,
        cashPct: model.cashPct,
        equityHoldings: model.equityHoldings,
        bondHoldings: model.bondHoldings,
        alternativeHoldings: model.alternativeHoldings,
        cashHoldings: model.cashHoldings,
        rebalanceFrequency: model.rebalanceFrequency,
        initialCapital,
        timeframe,
        startDate,
        endDate,
        benchmarkSymbol,
      });
      setResult(res);
    } catch (e) {
      setError(e instanceof Error ? e.message : '백테스트 실패');
    } finally {
      setLoading(false);
    }
  };

  const chartData = result
    ? result.timestamps.map((t, i) => ({
        timestamp: t,
        model: result.equityCurve[i] ?? null,
        benchmark: result.benchmarkCurve[i] ?? null,
      }))
    : [];

  const fmtPct = (v: number) => (v >= 0 ? '+' : '') + v.toFixed(2) + '%';
  const fmtMoney = (v: number) =>
    v.toLocaleString('ko-KR', { maximumFractionDigits: 0 });

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
      {/* Controls */}
      <div style={{
        background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, padding: 12,
        display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(140px, 1fr))', gap: 10,
      }}>
        <div>
          <label style={{ display: 'block', fontSize: '0.8rem', marginBottom: 4 }}>봉 타입</label>
          <select value={timeframe} onChange={(e) => setTimeframe(e.target.value)} style={{ width: '100%' }}>
            <option value="D1">일봉</option>
            <option value="W1">주봉</option>
            <option value="MN1">월봉</option>
          </select>
        </div>
        <div>
          <label style={{ display: 'block', fontSize: '0.8rem', marginBottom: 4 }}>시작일</label>
          <input type="date" value={startDate} onChange={(e) => setStartDate(e.target.value)} style={{ width: '100%' }} />
        </div>
        <div>
          <label style={{ display: 'block', fontSize: '0.8rem', marginBottom: 4 }}>종료일</label>
          <input type="date" value={endDate} onChange={(e) => setEndDate(e.target.value)} style={{ width: '100%' }} />
        </div>
        <div>
          <label style={{ display: 'block', fontSize: '0.8rem', marginBottom: 4 }}>초기 자본</label>
          <input
            type="number" min={1_000_000} step={1_000_000}
            value={initialCapital}
            onChange={(e) => setInitialCapital(parseFloat(e.target.value) || 0)}
            style={{ width: '100%' }}
          />
        </div>
        <div>
          <label style={{ display: 'block', fontSize: '0.8rem', marginBottom: 4 }}>벤치마크</label>
          <select value={benchmarkSymbol} onChange={(e) => setBenchmarkSymbol(e.target.value)} style={{ width: '100%' }}>
            {BENCHMARK_OPTIONS.map((b) => (
              <option key={b.symbol} value={b.symbol}>{b.label}</option>
            ))}
          </select>
        </div>
        <div style={{ display: 'flex', alignItems: 'flex-end' }}>
          <button
            onClick={run}
            disabled={loading}
            style={{
              width: '100%', padding: '8px 12px',
              background: 'var(--accent)', color: 'white', border: 'none', borderRadius: 6,
              fontWeight: 600, cursor: loading ? 'wait' : 'pointer',
            }}
          >
            {loading ? '백테스트 중...' : '모델 백테스트 실행'}
          </button>
        </div>
      </div>

      {error && (
        <div style={{
          padding: 10, background: 'var(--surface)', border: '1px solid var(--border)',
          borderLeft: '3px solid var(--error, #ef4444)', borderRadius: 6, fontSize: '0.85rem',
        }}>
          <strong style={{ color: 'var(--error, #ef4444)' }}>오류:</strong> {error}
        </div>
      )}

      {result && (
        <>
          {/* Warnings */}
          {result.warnings?.length > 0 && (
            <div style={{
              padding: 10, background: 'var(--surface-hover)', border: '1px solid var(--border)',
              borderLeft: '3px solid #d29922', borderRadius: 6, fontSize: '0.85rem',
            }}>
              <strong style={{ color: '#d29922' }}>⚠️ 경고</strong>
              <ul style={{ margin: '4px 0 0 0', paddingLeft: '1.2rem' }}>
                {result.warnings.map((w, i) => <li key={i}>{w}</li>)}
              </ul>
            </div>
          )}

          {/* Metrics card */}
          <div style={{
            background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, padding: 12,
            display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(140px, 1fr))', gap: 10,
          }}>
            <Metric label="총 수익률" value={fmtPct(result.metrics.totalReturnPct)}
              color={result.metrics.totalReturnPct >= 0 ? 'var(--success, #22c55e)' : 'var(--error, #ef4444)'} />
            <Metric label="CAGR" value={fmtPct(result.metrics.cagrPct)} />
            <Metric label="MDD" value={fmtPct(result.metrics.maxDrawdownPct)} color="var(--error, #ef4444)" />
            <Metric label="변동성(연)" value={result.metrics.volatilityPct.toFixed(2) + '%'} />
            <Metric label="Sharpe" value={result.metrics.sharpeRatio.toFixed(2)} />
            <Metric label={`벤치 수익률 (${benchmarkSymbol})`} value={fmtPct(result.metrics.benchmarkTotalReturnPct)} />
            <Metric label="Alpha (vs 벤치)" value={fmtPct(result.metrics.alphaPct)}
              color={result.metrics.alphaPct >= 0 ? 'var(--success, #22c55e)' : 'var(--error, #ef4444)'} />
          </div>

          {/* Equity curve vs benchmark */}
          <div style={{ background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, padding: 12 }}>
            <h5 style={{ margin: '0 0 8px', fontSize: '0.9rem' }}>누적 자산 추이 (vs 벤치마크)</h5>
            <div style={{ width: '100%', height: 320 }}>
              <ResponsiveContainer>
                <LineChart data={chartData} margin={{ top: 5, right: 10, left: 10, bottom: 5 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke="var(--border)" />
                  <XAxis dataKey="timestamp" stroke="var(--text-muted)" tick={{ fontSize: 10 }} interval="preserveStartEnd" />
                  <YAxis
                    stroke="var(--text-muted)"
                    tick={{ fontSize: 11 }}
                    tickFormatter={(v) => (v / 1_000_000).toFixed(1) + 'M'}
                  />
                  <Tooltip
                    contentStyle={{ background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, fontSize: '0.8rem' }}
                    formatter={(val: number) => fmtMoney(val) + '원'}
                  />
                  <Legend />
                  <Line type="monotone" dataKey="model" name={model.name || '모델'} stroke="var(--accent)" strokeWidth={2} dot={false} isAnimationActive={false} />
                  <Line type="monotone" dataKey="benchmark" name={benchmarkSymbol} stroke="var(--success, #22c55e)" strokeWidth={2} dot={false} isAnimationActive={false} />
                  {result.rebalanceEvents.map((ev, i) => (
                    <ReferenceLine key={i} x={ev.timestamp} stroke="#d29922" strokeDasharray="2 4" strokeWidth={1} />
                  ))}
                </LineChart>
              </ResponsiveContainer>
            </div>
            {result.rebalanceEvents.length > 0 && (
              <div style={{ marginTop: 6, fontSize: '0.75rem', color: 'var(--text-muted)' }}>
                점선 = 리밸런싱 시점 ({result.rebalanceEvents.length}회)
              </div>
            )}
          </div>

          {/* Final allocation */}
          <div style={{ background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, padding: 12 }}>
            <h5 style={{ margin: '0 0 8px', fontSize: '0.9rem' }}>백테스트 종료 시점 최종 비중</h5>
            <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '0.85rem' }}>
              <thead>
                <tr style={{ borderBottom: '1px solid var(--border)' }}>
                  <th style={{ padding: '6px 8px', textAlign: 'left' }}>구분</th>
                  <th style={{ padding: '6px 8px', textAlign: 'right' }}>금액</th>
                  <th style={{ padding: '6px 8px', textAlign: 'right' }}>비중</th>
                </tr>
              </thead>
              <tbody>
                <Row label="주식" value={result.finalAllocation.equityValue} pct={result.finalAllocation.equityPct} color="#3b82f6" />
                <Row label="채권" value={result.finalAllocation.bondValue} pct={result.finalAllocation.bondPct} color="#22c55e" />
                <Row label="대체 자산" value={result.finalAllocation.alternativeValue} pct={result.finalAllocation.alternativePct} color="#fbbf24" />
                <Row
                  label="주식 매수 대기 현금"
                  value={result.finalAllocation.pendingCashValue}
                  pct={result.finalAllocation.pendingCashPct}
                  color="#f59e0b"
                  hint="매수 신호 없거나 매도된 전략 슬롯의 자본 (다음 리밸런싱까지 대기)"
                />
                <Row label="현금" value={result.finalAllocation.cashValue} pct={result.finalAllocation.cashPct} color="#94a3b8" />
                <tr style={{ borderTop: '2px solid var(--border)', fontWeight: 600 }}>
                  <td style={{ padding: '6px 8px' }}>합계</td>
                  <td style={{ padding: '6px 8px', textAlign: 'right', fontFamily: 'var(--font-mono)' }}>{fmtMoney(result.finalAllocation.totalValue)}원</td>
                  <td style={{ padding: '6px 8px', textAlign: 'right' }}>100.0%</td>
                </tr>
              </tbody>
            </table>
          </div>

          {/* 자산군별 / 종목별 상세 누적 차트 */}
          <CategoryBreakdown result={result} />

          {/* 리밸런싱 주기별 구간 수익률 */}
          <RebalancePeriodBreakdown result={result} />
        </>
      )}
    </div>
  );
}

function Metric({ label, value, color }: { label: string; value: string; color?: string }) {
  return (
    <div>
      <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', marginBottom: 2 }}>{label}</div>
      <div style={{ fontWeight: 600, fontFamily: 'var(--font-mono)', color: color ?? 'inherit' }}>{value}</div>
    </div>
  );
}

function Row({ label, value, pct, color, hint }: { label: string; value: number; pct: number; color: string; hint?: string }) {
  return (
    <tr style={{ borderBottom: '1px solid var(--border)' }}>
      <td style={{ padding: '6px 8px' }}>
        <span style={{ display: 'inline-block', width: 10, height: 10, borderRadius: '50%', background: color, marginRight: 6 }} />
        {label}
        {hint && (
          <div style={{ fontSize: '0.7rem', color: 'var(--text-muted)', marginTop: 2, marginLeft: 16 }}>
            {hint}
          </div>
        )}
      </td>
      <td style={{ padding: '6px 8px', textAlign: 'right', fontFamily: 'var(--font-mono)' }}>
        {value.toLocaleString('ko-KR', { maximumFractionDigits: 0 })}원
      </td>
      <td style={{ padding: '6px 8px', textAlign: 'right', fontFamily: 'var(--font-mono)' }}>
        {pct.toFixed(2)}%
      </td>
    </tr>
  );
}
