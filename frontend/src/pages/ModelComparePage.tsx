import { useMemo, useState } from 'react';
import {
  LineChart, Line, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer, Legend,
} from 'recharts';
import { api } from '../api';
import { useModelStore } from '../hooks/useModelStore';
import type { PortfolioModel } from '../hooks/useModelStore';
import type { ModelBacktestResponseDto } from '../types';

const BENCHMARK_OPTIONS = [
  { symbol: 'SPY', label: 'S&P 500 (SPY)' },
  { symbol: 'QQQ', label: 'NASDAQ 100 (QQQ)' },
  { symbol: 'VTI', label: 'Total Market (VTI)' },
  { symbol: 'AGG', label: 'Aggregate Bond (AGG)' },
  { symbol: 'TLT', label: '20+ Year Treasury (TLT)' },
];

// 비교용 라인 색상 팔레트
const PALETTE = ['#3b82f6', '#22c55e', '#fbbf24', '#a855f7', '#06b6d4', '#ec4899', '#f97316', '#84cc16'];

function formatDate(d: Date) {
  return d.toISOString().slice(0, 10);
}

interface CompareEntry {
  modelId: string;
  modelName: string;
  color: string;
  result: ModelBacktestResponseDto;
}

export function ModelComparePage() {
  const { models } = useModelStore();
  const today = formatDate(new Date());
  const oneYearAgo = formatDate(new Date(Date.now() - 365 * 24 * 60 * 60 * 1000));

  const [selectedIds, setSelectedIds] = useState<string[]>([]);
  const [startDate, setStartDate] = useState(oneYearAgo);
  const [endDate, setEndDate] = useState(today);
  const [timeframe, setTimeframe] = useState('D1');
  const [initialCapital, setInitialCapital] = useState(10_000_000);
  const [benchmarkSymbol, setBenchmarkSymbol] = useState('SPY');
  const [normalized, setNormalized] = useState(true);
  const [loading, setLoading] = useState(false);
  const [progress, setProgress] = useState<{ done: number; total: number } | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [results, setResults] = useState<CompareEntry[]>([]);

  const savedModels = useMemo(() => [...models].reverse(), [models]);

  const toggleSelect = (id: string) => {
    setSelectedIds((prev) =>
      prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]
    );
  };

  const validateModel = (m: PortfolioModel): string | null => {
    const assetSum = m.equityPct + m.bondPct + m.alternativePct + m.cashPct;
    if (Math.abs(assetSum - 100) > 0.5) return `[${m.name}] 자산군 비중 합이 100%가 아님 (${assetSum.toFixed(1)}%)`;
    const check = (label: string, list: { weightPctWithinCategory: number }[]) => {
      if (list.length === 0) return null;
      const s = list.reduce((a, h) => a + h.weightPctWithinCategory, 0);
      if (Math.abs(s - 100) > 0.5) return `[${m.name}] ${label} 카테고리 비중 합 불일치 (${s.toFixed(1)}%)`;
      return null;
    };
    return (
      check('주식', m.equityHoldings)
      || check('채권', m.bondHoldings)
      || check('대체', m.alternativeHoldings)
      || check('현금', m.cashHoldings)
    );
  };

  const run = async () => {
    if (selectedIds.length < 2) {
      setError('비교하려면 2개 이상의 모델을 선택하세요.');
      return;
    }
    if (new Date(startDate) > new Date(endDate)) {
      setError('시작일이 종료일보다 늦습니다.');
      return;
    }
    const selectedModels = selectedIds
      .map((id) => models.find((m) => m.id === id))
      .filter((m): m is PortfolioModel => !!m);

    for (const m of selectedModels) {
      const v = validateModel(m);
      if (v) { setError(v); return; }
    }

    setLoading(true);
    setError(null);
    setResults([]);
    setProgress({ done: 0, total: selectedModels.length });

    const collected: CompareEntry[] = [];
    try {
      for (let i = 0; i < selectedModels.length; i++) {
        const m = selectedModels[i];
        const res = await api.runModelBacktest({
          modelName: m.name,
          equityPct: m.equityPct,
          bondPct: m.bondPct,
          alternativePct: m.alternativePct,
          cashPct: m.cashPct,
          equityHoldings: m.equityHoldings,
          bondHoldings: m.bondHoldings,
          alternativeHoldings: m.alternativeHoldings,
          cashHoldings: m.cashHoldings,
          rebalanceFrequency: m.rebalanceFrequency,
          initialCapital,
          timeframe,
          startDate,
          endDate,
          benchmarkSymbol,
        });
        collected.push({
          modelId: m.id,
          modelName: m.name,
          color: PALETTE[i % PALETTE.length],
          result: res,
        });
        setProgress({ done: i + 1, total: selectedModels.length });
      }
      setResults(collected);
    } catch (e) {
      setError(e instanceof Error ? e.message : '백테스트 실패');
    } finally {
      setLoading(false);
      setProgress(null);
    }
  };

  // 차트 데이터: 모든 모델의 timestamps를 union하지 않고, 첫 모델 기준
  // (동일 기간/봉 타입이므로 timestamps가 같다고 가정)
  const chartData = useMemo(() => {
    if (results.length === 0) return [];
    const baseTs = results[0].result.timestamps;
    return baseTs.map((t, i) => {
      const row: Record<string, number | string | null> = { timestamp: t };
      for (const r of results) {
        const v = r.result.equityCurve[i];
        if (v == null) {
          row[r.modelName] = null;
        } else if (normalized) {
          const first = r.result.equityCurve.find((x) => x != null && x > 0) ?? 1;
          row[r.modelName] = (v / first - 1) * 100;
        } else {
          row[r.modelName] = v;
        }
      }
      // 벤치마크는 첫 모델 기준 (모두 같은 벤치)
      const bench = results[0].result.benchmarkCurve[i];
      if (bench == null) {
        row[`${benchmarkSymbol} (벤치)`] = null;
      } else if (normalized) {
        const firstB = results[0].result.benchmarkCurve.find((x) => x != null && x > 0) ?? 1;
        row[`${benchmarkSymbol} (벤치)`] = (bench / firstB - 1) * 100;
      } else {
        row[`${benchmarkSymbol} (벤치)`] = bench;
      }
      return row;
    });
  }, [results, normalized, benchmarkSymbol]);

  // 메트릭 비교용 best/worst 인덱스 계산
  const metricStats = useMemo(() => {
    if (results.length === 0) return null;
    const metricKeys = ['totalReturnPct', 'cagrPct', 'sharpeRatio', 'maxDrawdownPct', 'volatilityPct', 'alphaPct'] as const;
    const stats: Record<string, { bestIdx: number; worstIdx: number }> = {};
    for (const k of metricKeys) {
      const values = results.map((r) => r.result.metrics[k]);
      // MDD, volatility는 작을수록 좋음 (반전)
      const lowerIsBetter = k === 'maxDrawdownPct' || k === 'volatilityPct';
      let bestIdx = 0, worstIdx = 0;
      for (let i = 1; i < values.length; i++) {
        if (lowerIsBetter ? values[i] > values[worstIdx] : values[i] < values[worstIdx]) worstIdx = i;
        if (lowerIsBetter ? values[i] < values[bestIdx] : values[i] > values[bestIdx]) bestIdx = i;
      }
      stats[k] = { bestIdx, worstIdx };
    }
    return stats;
  }, [results]);

  const fmtPct = (v: number) => (v >= 0 ? '+' : '') + v.toFixed(2) + '%';
  const fmtMoney = (v: number) => v.toLocaleString('ko-KR', { maximumFractionDigits: 0 });

  return (
    <div className="card">
      <h2>모델 비교</h2>
      <p style={{ fontSize: '0.9rem', color: 'var(--text-muted)', marginBottom: '1rem' }}>
        저장된 모델 중 2개 이상을 선택하여 동일 기간·자본·벤치마크 조건으로 백테스트를 실행하고, 누적 자산 추이와 핵심 지표를 나란히 비교합니다.
      </p>

      <div style={{ display: 'grid', gridTemplateColumns: 'minmax(0, 1fr) minmax(0, 2fr)', gap: 16, alignItems: 'flex-start' }}>
        {/* LEFT: model selector */}
        <div style={{ background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, padding: 12 }}>
          <h4 style={{ margin: '0 0 8px', fontSize: '0.9rem' }}>
            비교할 모델 선택 ({selectedIds.length}/{savedModels.length})
          </h4>
          {savedModels.length === 0 ? (
            <div style={{ fontSize: '0.85rem', color: 'var(--text-muted)' }}>
              저장된 모델이 없습니다. "모델 생성" 탭에서 모델을 먼저 저장하세요.
            </div>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 4, maxHeight: 360, overflowY: 'auto' }}>
              {savedModels.map((m) => {
                const checked = selectedIds.includes(m.id);
                return (
                  <label
                    key={m.id}
                    style={{
                      display: 'flex', alignItems: 'center', gap: 8,
                      padding: '6px 8px', borderRadius: 6,
                      background: checked ? 'var(--surface-hover)' : 'transparent',
                      cursor: 'pointer', fontSize: '0.9rem',
                    }}
                  >
                    <input type="checkbox" checked={checked} onChange={() => toggleSelect(m.id)} />
                    <span style={{ fontWeight: checked ? 600 : 400, flex: 1 }}>{m.name}</span>
                    <span style={{ fontSize: '0.7rem', color: 'var(--text-muted)' }}>
                      {m.equityPct.toFixed(0)}/{m.bondPct.toFixed(0)}/{m.alternativePct.toFixed(0)}/{m.cashPct.toFixed(0)}
                    </span>
                  </label>
                );
              })}
            </div>
          )}
          {savedModels.length > 0 && (
            <div style={{ display: 'flex', gap: 6, marginTop: 8 }}>
              <button
                onClick={() => setSelectedIds(savedModels.map((m) => m.id))}
                style={{ padding: '4px 10px', fontSize: '0.75rem', background: 'var(--surface-hover)', border: '1px solid var(--border)', borderRadius: 4 }}
              >
                전체 선택
              </button>
              <button
                onClick={() => setSelectedIds([])}
                style={{ padding: '4px 10px', fontSize: '0.75rem', background: 'var(--surface-hover)', border: '1px solid var(--border)', borderRadius: 4 }}
              >
                선택 해제
              </button>
            </div>
          )}
        </div>

        {/* RIGHT: backtest controls */}
        <div style={{ background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, padding: 12 }}>
          <h4 style={{ margin: '0 0 8px', fontSize: '0.9rem' }}>백테스트 조건 (모든 모델 공통)</h4>
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(140px, 1fr))', gap: 10 }}>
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
              <input type="number" min={1_000_000} step={1_000_000} value={initialCapital}
                onChange={(e) => setInitialCapital(parseFloat(e.target.value) || 0)} style={{ width: '100%' }} />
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
                disabled={loading || selectedIds.length < 2}
                style={{
                  width: '100%', padding: '8px 12px',
                  background: selectedIds.length < 2 ? 'var(--surface-hover)' : 'var(--accent)',
                  color: selectedIds.length < 2 ? 'var(--text-muted)' : 'white',
                  border: 'none', borderRadius: 6,
                  fontWeight: 600, cursor: loading ? 'wait' : 'pointer',
                }}
              >
                {loading
                  ? `실행 중 (${progress?.done ?? 0}/${progress?.total ?? 0})`
                  : `${selectedIds.length}개 모델 비교 실행`}
              </button>
            </div>
          </div>
        </div>
      </div>

      {error && (
        <div style={{
          marginTop: 12, padding: 10, background: 'var(--surface)', border: '1px solid var(--border)',
          borderLeft: '3px solid var(--error, #ef4444)', borderRadius: 6, fontSize: '0.85rem',
        }}>
          <strong style={{ color: 'var(--error, #ef4444)' }}>오류:</strong> {error}
        </div>
      )}

      {results.length > 0 && metricStats && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 12, marginTop: 16 }}>
          {/* Equity curve overlay */}
          <div style={{ background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, padding: 12 }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 8 }}>
              <h5 style={{ margin: 0, fontSize: '0.9rem' }}>누적 자산 추이 비교</h5>
              <label style={{ fontSize: '0.8rem', display: 'flex', alignItems: 'center', gap: 6 }}>
                <input type="checkbox" checked={normalized} onChange={(e) => setNormalized(e.target.checked)} />
                정규화 (시작 = 0%, 수익률로 표시)
              </label>
            </div>
            <div style={{ width: '100%', height: 380 }}>
              <ResponsiveContainer>
                <LineChart data={chartData} margin={{ top: 5, right: 10, left: 10, bottom: 5 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke="var(--border)" />
                  <XAxis dataKey="timestamp" stroke="var(--text-muted)" tick={{ fontSize: 10 }} interval="preserveStartEnd" />
                  <YAxis
                    stroke="var(--text-muted)"
                    tick={{ fontSize: 11 }}
                    tickFormatter={normalized
                      ? (v) => (v >= 0 ? '+' : '') + v.toFixed(0) + '%'
                      : (v) => (v / 1_000_000).toFixed(1) + 'M'}
                  />
                  <Tooltip
                    contentStyle={{ background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, fontSize: '0.8rem' }}
                    formatter={normalized
                      ? (val: number) => (val >= 0 ? '+' : '') + val.toFixed(2) + '%'
                      : (val: number) => fmtMoney(val) + '원'}
                  />
                  <Legend wrapperStyle={{ fontSize: '0.75rem' }} />
                  {results.map((r) => (
                    <Line key={r.modelId} type="monotone" dataKey={r.modelName}
                      stroke={r.color} strokeWidth={2} dot={false} isAnimationActive={false}
                      connectNulls />
                  ))}
                  <Line type="monotone" dataKey={`${benchmarkSymbol} (벤치)`}
                    stroke="var(--text-muted)" strokeWidth={1.5} strokeDasharray="4 4"
                    dot={false} isAnimationActive={false} connectNulls />
                </LineChart>
              </ResponsiveContainer>
            </div>
          </div>

          {/* Metrics comparison table */}
          <div style={{ background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, padding: 12, overflowX: 'auto' }}>
            <h5 style={{ margin: '0 0 8px', fontSize: '0.9rem' }}>핵심 지표 비교</h5>
            <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '0.85rem', minWidth: 720 }}>
              <thead>
                <tr style={{ borderBottom: '1px solid var(--border)' }}>
                  <th style={{ padding: '6px 8px', textAlign: 'left' }}>모델</th>
                  <th style={{ padding: '6px 8px', textAlign: 'right' }}>총 수익률</th>
                  <th style={{ padding: '6px 8px', textAlign: 'right' }}>CAGR</th>
                  <th style={{ padding: '6px 8px', textAlign: 'right' }}>Sharpe</th>
                  <th style={{ padding: '6px 8px', textAlign: 'right' }}>MDD</th>
                  <th style={{ padding: '6px 8px', textAlign: 'right' }}>변동성(연)</th>
                  <th style={{ padding: '6px 8px', textAlign: 'right' }}>Alpha (vs 벤치)</th>
                  <th style={{ padding: '6px 8px', textAlign: 'right' }}>최종 평가액</th>
                </tr>
              </thead>
              <tbody>
                {results.map((r, idx) => (
                  <tr key={r.modelId} style={{ borderBottom: '1px solid var(--border)' }}>
                    <td style={{ padding: '6px 8px' }}>
                      <span style={{ display: 'inline-block', width: 10, height: 10, borderRadius: '50%', background: r.color, marginRight: 6 }} />
                      {r.modelName}
                    </td>
                    <MetricCell value={r.result.metrics.totalReturnPct} fmt={fmtPct}
                      best={metricStats.totalReturnPct.bestIdx === idx} worst={metricStats.totalReturnPct.worstIdx === idx} />
                    <MetricCell value={r.result.metrics.cagrPct} fmt={fmtPct}
                      best={metricStats.cagrPct.bestIdx === idx} worst={metricStats.cagrPct.worstIdx === idx} />
                    <MetricCell value={r.result.metrics.sharpeRatio} fmt={(v) => v.toFixed(2)}
                      best={metricStats.sharpeRatio.bestIdx === idx} worst={metricStats.sharpeRatio.worstIdx === idx} />
                    <MetricCell value={r.result.metrics.maxDrawdownPct} fmt={fmtPct}
                      best={metricStats.maxDrawdownPct.bestIdx === idx} worst={metricStats.maxDrawdownPct.worstIdx === idx} />
                    <MetricCell value={r.result.metrics.volatilityPct} fmt={(v) => v.toFixed(2) + '%'}
                      best={metricStats.volatilityPct.bestIdx === idx} worst={metricStats.volatilityPct.worstIdx === idx} />
                    <MetricCell value={r.result.metrics.alphaPct} fmt={fmtPct}
                      best={metricStats.alphaPct.bestIdx === idx} worst={metricStats.alphaPct.worstIdx === idx} />
                    <td style={{ padding: '6px 8px', textAlign: 'right', fontFamily: 'var(--font-mono)' }}>
                      {fmtMoney(r.result.finalAllocation.totalValue)}원
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
            <div style={{ marginTop: 6, fontSize: '0.7rem', color: 'var(--text-muted)' }}>
              <span style={{ color: 'var(--success, #22c55e)', fontWeight: 600 }}>녹색</span> = 해당 지표 최고,
              <span style={{ color: 'var(--error, #ef4444)', fontWeight: 600, marginLeft: 6 }}>빨강</span> = 최저. MDD·변동성은 작을수록 좋음.
            </div>
          </div>

          {/* Final allocation comparison */}
          <div style={{ background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, padding: 12, overflowX: 'auto' }}>
            <h5 style={{ margin: '0 0 8px', fontSize: '0.9rem' }}>최종 비중 비교</h5>
            <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '0.85rem', minWidth: 600 }}>
              <thead>
                <tr style={{ borderBottom: '1px solid var(--border)' }}>
                  <th style={{ padding: '6px 8px', textAlign: 'left' }}>모델</th>
                  <th style={{ padding: '6px 8px', textAlign: 'right' }}>주식</th>
                  <th style={{ padding: '6px 8px', textAlign: 'right' }}>채권</th>
                  <th style={{ padding: '6px 8px', textAlign: 'right' }}>대체</th>
                  <th style={{ padding: '6px 8px', textAlign: 'right' }}>대기 현금</th>
                  <th style={{ padding: '6px 8px', textAlign: 'right' }}>현금</th>
                  <th style={{ padding: '6px 8px', textAlign: 'right' }}>리밸런싱</th>
                </tr>
              </thead>
              <tbody>
                {results.map((r) => (
                  <tr key={r.modelId} style={{ borderBottom: '1px solid var(--border)' }}>
                    <td style={{ padding: '6px 8px' }}>
                      <span style={{ display: 'inline-block', width: 10, height: 10, borderRadius: '50%', background: r.color, marginRight: 6 }} />
                      {r.modelName}
                    </td>
                    <td style={{ padding: '6px 8px', textAlign: 'right', fontFamily: 'var(--font-mono)' }}>{r.result.finalAllocation.equityPct.toFixed(1)}%</td>
                    <td style={{ padding: '6px 8px', textAlign: 'right', fontFamily: 'var(--font-mono)' }}>{r.result.finalAllocation.bondPct.toFixed(1)}%</td>
                    <td style={{ padding: '6px 8px', textAlign: 'right', fontFamily: 'var(--font-mono)' }}>{r.result.finalAllocation.alternativePct.toFixed(1)}%</td>
                    <td style={{ padding: '6px 8px', textAlign: 'right', fontFamily: 'var(--font-mono)' }}>{r.result.finalAllocation.pendingCashPct.toFixed(1)}%</td>
                    <td style={{ padding: '6px 8px', textAlign: 'right', fontFamily: 'var(--font-mono)' }}>{r.result.finalAllocation.cashPct.toFixed(1)}%</td>
                    <td style={{ padding: '6px 8px', textAlign: 'right', fontFamily: 'var(--font-mono)' }}>{r.result.rebalanceEvents.length}회</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
}

function MetricCell({ value, fmt, best, worst }: { value: number; fmt: (v: number) => string; best: boolean; worst: boolean }) {
  const color = best ? 'var(--success, #22c55e)' : worst ? 'var(--error, #ef4444)' : 'inherit';
  const weight = best || worst ? 600 : 400;
  return (
    <td style={{ padding: '6px 8px', textAlign: 'right', fontFamily: 'var(--font-mono)', color, fontWeight: weight }}>
      {fmt(value)}
    </td>
  );
}
