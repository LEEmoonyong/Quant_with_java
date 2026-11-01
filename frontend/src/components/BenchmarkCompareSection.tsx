import { useState, useMemo, useEffect, useCallback } from 'react';
import { api } from '../api';
import {
  LineChart, Line, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer, Legend,
  AreaChart, Area, BarChart, Bar as RechartsBar, ReferenceLine,
} from 'recharts';
import type { BacktestResponseDto, BenchmarkAnalyzeResponseDto } from '../types';

interface Props {
  result: BacktestResponseDto;
}

const POPULAR_BENCHMARKS = [
  { symbol: 'SPY', label: 'S&P 500 (SPY)' },
  { symbol: 'QQQ', label: 'NASDAQ 100 (QQQ)' },
  { symbol: 'IWM', label: 'Russell 2000 (IWM)' },
  { symbol: 'DIA', label: 'Dow Jones (DIA)' },
  { symbol: 'VTI', label: 'Total Market (VTI)' },
  { symbol: 'EFA', label: 'EAFE (EFA)' },
  { symbol: 'EEM', label: 'Emerging Markets (EEM)' },
  { symbol: 'TLT', label: '20+ Year Treasury (TLT)' },
  { symbol: 'GLD', label: 'Gold (GLD)' },
];

type ChartView = 'cumulative' | 'drawdown' | 'excess';

export function BenchmarkCompareSection({ result }: Props) {
  const [benchmarkSymbol, setBenchmarkSymbol] = useState('SPY');
  const [loading, setLoading] = useState(false);
  const [benchResult, setBenchResult] = useState<BenchmarkAnalyzeResponseDto | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [chartView, setChartView] = useState<ChartView>('cumulative');

  const analyze = useCallback(async () => {
    const strategyCurve = result.equityCurve ?? [];
    if (strategyCurve.length < 2) {
      setError('전략 자산곡선이 없습니다.');
      return;
    }

    const mc = result.marketContext;
    if (!mc) {
      setError('시장 컨텍스트 정보가 없습니다.');
      return;
    }

    setLoading(true);
    setError(null);
    try {
      const res = await api.analyzeBenchmarkBySymbol({
        strategyEquityCurve: strategyCurve,
        benchmarkSymbol,
        timeframe: mc.timeframe ?? 'D1',
        startDate: mc.startDate,
        endDate: mc.endDate,
      });
      setBenchResult(res);
    } catch (e) {
      setError(e instanceof Error ? e.message : '분석 실패');
    } finally {
      setLoading(false);
    }
  }, [result, benchmarkSymbol]);

  // 결과/벤치마크가 준비되면 자동으로 비교 분석 (기본 S&P 500)
  useEffect(() => {
    analyze();
  }, [analyze]);

  const strategyVolatility = useMemo(() => {
    if (!benchResult?.strategyPeriodReturns?.length) return null;
    const returns = benchResult.strategyPeriodReturns;
    const mean = returns.reduce((a, b) => a + b, 0) / returns.length;
    const variance = returns.reduce((a, r) => a + (r - mean) ** 2, 0) / returns.length;
    return Math.sqrt(variance) * Math.sqrt(252) * 100;
  }, [benchResult]);

  const benchmarkVolatility = useMemo(() => {
    if (!benchResult?.benchmarkPeriodReturns?.length) return null;
    const returns = benchResult.benchmarkPeriodReturns;
    const mean = returns.reduce((a, b) => a + b, 0) / returns.length;
    const variance = returns.reduce((a, r) => a + (r - mean) ** 2, 0) / returns.length;
    return Math.sqrt(variance) * Math.sqrt(252) * 100;
  }, [benchResult]);

  const strategyTotalReturn = useMemo(() => {
    if (!benchResult?.strategyEquityCurve?.length) return null;
    const curve = benchResult.strategyEquityCurve;
    return ((curve[curve.length - 1] / curve[0]) - 1) * 100;
  }, [benchResult]);

  const benchmarkTotalReturn = useMemo(() => {
    if (!benchResult?.benchmarkEquityCurve?.length) return null;
    const curve = benchResult.benchmarkEquityCurve;
    return ((curve[curve.length - 1] / curve[0]) - 1) * 100;
  }, [benchResult]);

  const excessReturnChart = useMemo(() => {
    if (!benchResult?.chartData?.length) return [];
    let cumulativeExcess = 0;
    return benchResult.chartData.map((d) => {
      const excess = d.strategyCumulativeReturnPct - d.benchmarkCumulativeReturnPct;
      cumulativeExcess = excess;
      return { timestamp: d.timestamp, excessReturn: +cumulativeExcess.toFixed(2) };
    });
  }, [benchResult]);

  const fmtPct = (v: number | null | undefined) =>
    v != null ? (v >= 0 ? '+' : '') + v.toFixed(2) + '%' : '—';
  const fmtNum = (v: number | null | undefined) =>
    v != null ? v.toFixed(2) : '—';

  const getColor = (val: number | null | undefined, inverse = false) => {
    if (val == null) return 'inherit';
    const positive = inverse ? val < 0 : val > 0;
    return positive ? 'var(--success, #22c55e)' : val < 0 && !inverse ? 'var(--error, #ef4444)' : 'inherit';
  };

  return (
    <div style={{ marginTop: '1rem', background: 'var(--surface-hover)', borderRadius: 8, overflow: 'hidden' }}>
      {/* Header - always visible */}
      <div
        style={{
          padding: '0.75rem 1rem',
          display: 'flex',
          alignItems: 'center',
          gap: 10,
          flexWrap: 'wrap',
        }}
      >
        <span style={{ fontWeight: 600, flex: 1, minWidth: 160 }}>
          📊 벤치마크 대비 비교
          <span style={{ fontWeight: 400, fontSize: '0.85rem', marginLeft: 8, color: 'var(--text-muted)' }}>
            vs {benchmarkSymbol}
          </span>
        </span>
        {/* Benchmark selector */}
        <label style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>벤치마크</label>
        <select
          value={benchmarkSymbol}
          onChange={(e) => setBenchmarkSymbol(e.target.value)}
          style={{
            padding: '6px 10px', borderRadius: 6,
            background: 'var(--surface)', border: '1px solid var(--border)',
            color: 'inherit', fontSize: '0.85rem',
          }}
        >
          {POPULAR_BENCHMARKS.map(b => (
            <option key={b.symbol} value={b.symbol}>{b.label}</option>
          ))}
        </select>
        {loading && (
          <span style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>분석 중…</span>
        )}
      </div>

      <div style={{ padding: '0 1rem 1rem' }}>
          {error && (
            <div style={{
              padding: 8, marginBottom: 12,
              background: 'var(--surface)', border: '1px solid var(--border)',
              borderLeft: '3px solid var(--error, #ef4444)',
              borderRadius: 6, color: 'inherit', fontSize: '0.85rem',
            }}>
              <strong style={{ color: 'var(--error, #ef4444)' }}>오류:</strong> {error}
            </div>
          )}

          {benchResult && (
            <>
              {/* Metrics comparison table */}
              <div style={{
                background: 'var(--surface)', borderRadius: 8,
                border: '1px solid var(--border)', overflow: 'hidden', marginBottom: 16,
              }}>
                <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '0.85rem' }}>
                  <thead>
                    <tr style={{ borderBottom: '2px solid var(--border)' }}>
                      <th style={{ padding: '10px 12px', textAlign: 'left', fontWeight: 600 }}>지표</th>
                      <th style={{ padding: '10px 12px', textAlign: 'right', fontWeight: 600, color: 'var(--accent)' }}>
                        전략
                      </th>
                      <th style={{ padding: '10px 12px', textAlign: 'right', fontWeight: 600, color: 'var(--success, #22c55e)' }}>
                        {benchmarkSymbol}
                      </th>
                      <th style={{ padding: '10px 12px', textAlign: 'right', fontWeight: 600 }}>차이</th>
                    </tr>
                  </thead>
                  <tbody>
                    {(() => {
                      const rows: Array<{
                        label: string;
                        strategy: string;
                        benchmark: string;
                        diff: number | null;
                        diffStr: string;
                        diffColor: string;
                        inverseColor?: boolean;
                      }> = [
                        {
                          label: '총 수익률',
                          strategy: fmtPct(strategyTotalReturn),
                          benchmark: fmtPct(benchmarkTotalReturn),
                          diff: strategyTotalReturn != null && benchmarkTotalReturn != null
                            ? strategyTotalReturn - benchmarkTotalReturn : null,
                          diffStr: strategyTotalReturn != null && benchmarkTotalReturn != null
                            ? fmtPct(strategyTotalReturn - benchmarkTotalReturn) : '—',
                          diffColor: getColor(
                            strategyTotalReturn != null && benchmarkTotalReturn != null
                              ? strategyTotalReturn - benchmarkTotalReturn : null
                          ),
                        },
                        {
                          label: '초과수익 (Alpha)',
                          strategy: fmtPct(benchResult.metrics.alphaPct),
                          benchmark: '—',
                          diff: benchResult.metrics.alphaPct,
                          diffStr: fmtPct(benchResult.metrics.alphaPct),
                          diffColor: getColor(benchResult.metrics.alphaPct),
                        },
                        {
                          label: '최대 낙폭 (MDD)',
                          strategy: fmtPct(-benchResult.metrics.strategyMaxDrawdownPct),
                          benchmark: fmtPct(-benchResult.metrics.benchmarkMaxDrawdownPct),
                          diff: benchResult.metrics.benchmarkMaxDrawdownPct - benchResult.metrics.strategyMaxDrawdownPct,
                          diffStr: fmtPct(benchResult.metrics.benchmarkMaxDrawdownPct - benchResult.metrics.strategyMaxDrawdownPct),
                          diffColor: getColor(benchResult.metrics.benchmarkMaxDrawdownPct - benchResult.metrics.strategyMaxDrawdownPct),
                        },
                        {
                          label: '연간 변동성',
                          strategy: strategyVolatility != null ? strategyVolatility.toFixed(2) + '%' : '—',
                          benchmark: benchmarkVolatility != null ? benchmarkVolatility.toFixed(2) + '%' : '—',
                          diff: strategyVolatility != null && benchmarkVolatility != null
                            ? benchmarkVolatility - strategyVolatility : null,
                          diffStr: strategyVolatility != null && benchmarkVolatility != null
                            ? fmtPct(benchmarkVolatility - strategyVolatility) : '—',
                          diffColor: getColor(
                            strategyVolatility != null && benchmarkVolatility != null
                              ? benchmarkVolatility - strategyVolatility : null
                          ),
                        },
                        {
                          label: 'Beta',
                          strategy: fmtNum(benchResult.metrics.beta),
                          benchmark: '1.00',
                          diff: null,
                          diffStr: '—',
                          diffColor: 'inherit',
                        },
                        {
                          label: 'Information Ratio',
                          strategy: fmtNum(benchResult.metrics.informationRatio),
                          benchmark: '—',
                          diff: benchResult.metrics.informationRatio,
                          diffStr: fmtNum(benchResult.metrics.informationRatio),
                          diffColor: getColor(benchResult.metrics.informationRatio),
                        },
                        {
                          label: 'Tracking Error',
                          strategy: fmtPct(benchResult.metrics.trackingErrorPct),
                          benchmark: '—',
                          diff: null,
                          diffStr: '—',
                          diffColor: 'inherit',
                        },
                      ];

                      return rows.map((row, i) => (
                        <tr key={row.label} style={{
                          borderBottom: i < rows.length - 1 ? '1px solid var(--border)' : 'none',
                        }}>
                          <td style={{ padding: '8px 12px', fontWeight: 500 }}>{row.label}</td>
                          <td style={{ padding: '8px 12px', textAlign: 'right', fontFamily: 'var(--font-mono)' }}>
                            {row.strategy}
                          </td>
                          <td style={{ padding: '8px 12px', textAlign: 'right', fontFamily: 'var(--font-mono)' }}>
                            {row.benchmark}
                          </td>
                          <td style={{
                            padding: '8px 12px', textAlign: 'right',
                            fontFamily: 'var(--font-mono)', fontWeight: 600,
                            color: row.diffColor,
                          }}>
                            {row.diffStr}
                          </td>
                        </tr>
                      ));
                    })()}
                  </tbody>
                </table>
              </div>

              {/* Chart view tabs */}
              <div style={{ display: 'flex', gap: 4, marginBottom: 8 }}>
                {([
                  { key: 'cumulative' as const, label: '누적 수익률' },
                  { key: 'drawdown' as const, label: '드로다운' },
                  { key: 'excess' as const, label: '초과 수익률' },
                ]).map(tab => (
                  <button
                    key={tab.key}
                    onClick={() => setChartView(tab.key)}
                    style={{
                      padding: '6px 14px', borderRadius: 6, border: 'none',
                      background: chartView === tab.key ? 'var(--accent)' : 'var(--surface)',
                      color: chartView === tab.key ? 'white' : 'inherit',
                      cursor: 'pointer', fontSize: '0.8rem', fontWeight: 500,
                    }}
                  >
                    {tab.label}
                  </button>
                ))}
              </div>

              {/* Charts */}
              {benchResult.chartData?.length > 0 && (
                <div style={{
                  background: 'var(--surface)', borderRadius: 8,
                  border: '1px solid var(--border)', padding: '12px 8px 8px',
                }}>
                  {chartView === 'cumulative' && (
                    <div style={{ width: '100%', height: 300 }}>
                      <ResponsiveContainer>
                        <LineChart data={benchResult.chartData} margin={{ top: 5, right: 10, left: 10, bottom: 5 }}>
                          <CartesianGrid strokeDasharray="3 3" stroke="var(--border)" />
                          <XAxis
                            dataKey="timestamp"
                            stroke="var(--text-muted)"
                            tick={{ fontSize: 10 }}
                            interval="preserveStartEnd"
                          />
                          <YAxis
                            stroke="var(--text-muted)"
                            tick={{ fontSize: 11 }}
                            tickFormatter={(v) => v.toFixed(1) + '%'}
                          />
                          <Tooltip
                            contentStyle={{
                              background: 'var(--surface)', border: '1px solid var(--border)',
                              borderRadius: 8, fontSize: '0.8rem',
                            }}
                            formatter={(val: number) => [val.toFixed(2) + '%']}
                          />
                          <Legend />
                          <Line
                            type="monotone" dataKey="strategyCumulativeReturnPct"
                            name="전략" stroke="var(--accent)"
                            strokeWidth={2} dot={false} isAnimationActive={false}
                          />
                          <Line
                            type="monotone" dataKey="benchmarkCumulativeReturnPct"
                            name={benchmarkSymbol} stroke="var(--success, #22c55e)"
                            strokeWidth={2} dot={false} isAnimationActive={false}
                          />
                        </LineChart>
                      </ResponsiveContainer>
                    </div>
                  )}

                  {chartView === 'drawdown' && (
                    <div style={{ width: '100%', height: 300 }}>
                      <ResponsiveContainer>
                        <AreaChart data={benchResult.chartData} margin={{ top: 5, right: 10, left: 10, bottom: 5 }}>
                          <CartesianGrid strokeDasharray="3 3" stroke="var(--border)" />
                          <XAxis
                            dataKey="timestamp"
                            stroke="var(--text-muted)"
                            tick={{ fontSize: 10 }}
                            interval="preserveStartEnd"
                          />
                          <YAxis
                            stroke="var(--text-muted)"
                            tick={{ fontSize: 11 }}
                            tickFormatter={(v) => v.toFixed(1) + '%'}
                          />
                          <Tooltip
                            contentStyle={{
                              background: 'var(--surface)', border: '1px solid var(--border)',
                              borderRadius: 8, fontSize: '0.8rem',
                            }}
                            formatter={(val: number) => [val.toFixed(2) + '%']}
                          />
                          <Legend />
                          <ReferenceLine y={0} stroke="var(--text-muted)" strokeDasharray="3 3" />
                          <Area
                            type="monotone" dataKey="strategyDrawdownPct"
                            name="전략 DD" stroke="var(--accent)" fill="var(--accent)"
                            fillOpacity={0.15} strokeWidth={1.5} dot={false} isAnimationActive={false}
                          />
                          <Area
                            type="monotone" dataKey="benchmarkDrawdownPct"
                            name={`${benchmarkSymbol} DD`} stroke="var(--success, #22c55e)"
                            fill="var(--success, #22c55e)"
                            fillOpacity={0.1} strokeWidth={1.5} dot={false} isAnimationActive={false}
                          />
                        </AreaChart>
                      </ResponsiveContainer>
                    </div>
                  )}

                  {chartView === 'excess' && excessReturnChart.length > 0 && (
                    <div style={{ width: '100%', height: 300 }}>
                      <ResponsiveContainer>
                        <BarChart data={excessReturnChart} margin={{ top: 5, right: 10, left: 10, bottom: 5 }}>
                          <CartesianGrid strokeDasharray="3 3" stroke="var(--border)" />
                          <XAxis
                            dataKey="timestamp"
                            stroke="var(--text-muted)"
                            tick={{ fontSize: 10 }}
                            interval="preserveStartEnd"
                          />
                          <YAxis
                            stroke="var(--text-muted)"
                            tick={{ fontSize: 11 }}
                            tickFormatter={(v) => v.toFixed(1) + '%'}
                          />
                          <Tooltip
                            contentStyle={{
                              background: 'var(--surface)', border: '1px solid var(--border)',
                              borderRadius: 8, fontSize: '0.8rem',
                            }}
                            formatter={(val: number) => [val.toFixed(2) + '%', '초과 수익률']}
                          />
                          <ReferenceLine y={0} stroke="var(--text-muted)" strokeDasharray="3 3" />
                          <RechartsBar
                            dataKey="excessReturn"
                            name="초과 수익률"
                            isAnimationActive={false}
                            fill="var(--accent)"
                          />
                        </BarChart>
                      </ResponsiveContainer>
                    </div>
                  )}
                </div>
              )}

              {/* Summary badge */}
              {strategyTotalReturn != null && benchmarkTotalReturn != null && (
                <div style={{
                  marginTop: 12, padding: '10px 14px',
                  background: 'var(--surface)', borderRadius: 8,
                  border: '1px solid var(--border)',
                  fontSize: '0.85rem', display: 'flex', gap: 16, flexWrap: 'wrap',
                }}>
                  <div>
                    <span style={{ color: 'var(--text-muted)' }}>전략:</span>{' '}
                    <strong style={{ color: getColor(strategyTotalReturn) }}>{fmtPct(strategyTotalReturn)}</strong>
                  </div>
                  <div>
                    <span style={{ color: 'var(--text-muted)' }}>{benchmarkSymbol}:</span>{' '}
                    <strong style={{ color: getColor(benchmarkTotalReturn) }}>{fmtPct(benchmarkTotalReturn)}</strong>
                  </div>
                  <div>
                    <span style={{ color: 'var(--text-muted)' }}>Alpha:</span>{' '}
                    <strong style={{ color: getColor(benchResult.metrics.alphaPct) }}>
                      {fmtPct(benchResult.metrics.alphaPct)}
                    </strong>
                  </div>
                  <div>
                    <span style={{ color: 'var(--text-muted)' }}>
                      {strategyTotalReturn > benchmarkTotalReturn ? '✅ 벤치마크 초과 달성' : '❌ 벤치마크 미달'}
                    </span>
                  </div>
                </div>
              )}
            </>
          )}

          {!benchResult && loading && (
            <div style={{ fontSize: '0.85rem', color: 'var(--text-muted)', textAlign: 'center', padding: '12px 0' }}>
              벤치마크 비교 분석 중…
            </div>
          )}
        </div>
    </div>
  );
}
