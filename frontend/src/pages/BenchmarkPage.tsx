import { useState } from 'react';
import { api } from '../api';
import { LineChart, Line, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer, Legend } from 'recharts';
import { generateSampleBars, DEFAULT_BAR_COUNT } from '../utils/sampleData';
import { parseCsvBars } from '../utils/csvBars';
import type { BenchmarkAnalyzeRequestDto, BenchmarkAnalyzeResponseDto } from '../types';

function parseNumbers(text: string): number[] {
  return text
    .replace(/[\[\],]/g, ' ')
    .split(/\s+/)
    .filter(Boolean)
    .map((s) => parseFloat(s.trim()))
    .filter((n) => !isNaN(n));
}

function generateSampleEquity(count: number, drift = 0.0002, vol = 0.01): number[] {
  const out: number[] = [1_000_000];
  for (let i = 1; i < count; i++) {
    const ret = drift + (Math.random() - 0.5) * vol;
    out.push(out[i - 1] * (1 + ret));
  }
  return out;
}

export function BenchmarkPage() {
  const [strategyEquityText, setStrategyEquityText] = useState('');
  const [benchmarkMode, setBenchmarkMode] = useState<'equity' | 'returns'>('equity');
  const [benchmarkEquityText, setBenchmarkEquityText] = useState('');
  const [benchmarkReturnsText, setBenchmarkReturnsText] = useState('');
  const [initialCapital, setInitialCapital] = useState(1_000_000);
  const [barSource, setBarSource] = useState<'none' | 'sample' | 'csv'>('sample');
  const [barCount, setBarCount] = useState(DEFAULT_BAR_COUNT);
  const [csvText, setCsvText] = useState('');
  const [loading, setLoading] = useState(false);
  const [result, setResult] = useState<BenchmarkAnalyzeResponseDto | null>(null);
  const [error, setError] = useState<string | null>(null);

  const generateSample = () => {
    const strat = generateSampleEquity(barCount, 0.0003, 0.015);
    const bench = generateSampleEquity(barCount, 0.0001, 0.012);
    setStrategyEquityText(strat.join(', '));
    setBenchmarkEquityText(bench.join(', '));
    setBenchmarkReturnsText(
      Array.from({ length: barCount - 1 }, () => ((Math.random() - 0.48) * 0.02).toFixed(6)).join(', ')
    );
  };

  const analyze = async () => {
    const strategyEquityCurve = parseNumbers(strategyEquityText);
    if (strategyEquityCurve.length < 2) {
      setError('전략 자산곡선은 최소 2개 이상이어야 합니다.');
      return;
    }

    const bars =
      barSource === 'csv' && csvText.trim()
        ? parseCsvBars(csvText)
        : barSource === 'sample'
          ? generateSampleBars(barCount)
          : undefined;

    setLoading(true);
    setError(null);
    setResult(null);
    try {
      const request: BenchmarkAnalyzeRequestDto = {
        strategyEquityCurve,
        bars: bars ?? undefined,
      };
      if (benchmarkMode === 'equity') {
        const bench = parseNumbers(benchmarkEquityText);
        if (bench.length < 2) {
          setError('벤치마크 자산곡선은 최소 2개 이상이어야 합니다.');
          setLoading(false);
          return;
        }
        request.benchmarkEquityCurve = bench;
      } else {
        const ret = parseNumbers(benchmarkReturnsText);
        if (ret.length < 1) {
          setError('벤치마크 수익률을 입력하세요.');
          setLoading(false);
          return;
        }
        request.benchmarkPeriodReturns = ret;
        request.initialCapital = initialCapital;
      }
      const res = await api.analyzeBenchmark(request);
      setResult(res);
    } catch (e) {
      setError(e instanceof Error ? e.message : '분석 실패');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="card">
      <h2>벤치마크 비교 분석</h2>
      <p style={{ fontSize: '0.9rem', color: 'var(--text-secondary)', marginBottom: '1rem' }}>
        전략 자산곡선과 벤치마크를 비교하여 Alpha, Beta, Tracking Error, Information Ratio 등을 계산합니다.
      </p>

      <div style={{ marginBottom: '1rem' }}>
        <button onClick={generateSample} style={{ background: 'var(--surface-hover)' }}>
          샘플 데이터 생성
        </button>
      </div>

      <div style={{ display: 'grid', gap: '1rem', marginBottom: '1rem' }}>
        <div>
          <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>전략 자산곡선 (쉼표/공백 구분)</label>
          <textarea
            value={strategyEquityText}
            onChange={(e) => setStrategyEquityText(e.target.value)}
            placeholder="1000000, 1005000, 1012000, ..."
            rows={3}
            style={{ width: '100%', fontFamily: 'var(--font-mono)', fontSize: '0.85rem' }}
          />
        </div>

        <div>
          <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>벤치마크 입력 방식</label>
          <select value={benchmarkMode} onChange={(e) => setBenchmarkMode(e.target.value as 'equity' | 'returns')}>
            <option value="equity">자산곡선</option>
            <option value="returns">기간별 수익률</option>
          </select>
        </div>

        {benchmarkMode === 'equity' && (
          <div>
            <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>벤치마크 자산곡선</label>
            <textarea
              value={benchmarkEquityText}
              onChange={(e) => setBenchmarkEquityText(e.target.value)}
              placeholder="1000000, 1003000, 1008000, ..."
              rows={3}
              style={{ width: '100%', fontFamily: 'var(--font-mono)', fontSize: '0.85rem' }}
            />
          </div>
        )}

        {benchmarkMode === 'returns' && (
          <>
            <div>
              <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>벤치마크 기간별 수익률</label>
              <textarea
                value={benchmarkReturnsText}
                onChange={(e) => setBenchmarkReturnsText(e.target.value)}
                placeholder="0.001, -0.002, 0.003, ..."
                rows={3}
                style={{ width: '100%', fontFamily: 'var(--font-mono)', fontSize: '0.85rem' }}
              />
            </div>
            <div>
              <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>초기자본 (수익률 누적용)</label>
              <input type="number" value={initialCapital} onChange={(e) => setInitialCapital(Number(e.target.value))} step={10000} />
            </div>
          </>
        )}

        <div>
          <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>차트 시간축용 바 데이터</label>
          <select value={barSource} onChange={(e) => setBarSource(e.target.value as 'none' | 'sample' | 'csv')}>
            <option value="none">없음</option>
            <option value="sample">샘플 (봉 개수)</option>
            <option value="csv">CSV 입력</option>
          </select>
          {barSource === 'sample' && (
            <input type="number" value={barCount} onChange={(e) => setBarCount(Number(e.target.value))} min={10} max={5000} style={{ marginLeft: 8, width: 100 }} />
          )}
        </div>

        {barSource === 'csv' && (
          <div>
            <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>CSV (timestamp,open,high,low,close,volume)</label>
            <textarea
              value={csvText}
              onChange={(e) => setCsvText(e.target.value)}
              placeholder="2024-01-01,100,102,99,101,1000000"
              rows={4}
              style={{ width: '100%', fontFamily: 'var(--font-mono)', fontSize: '0.85rem' }}
            />
          </div>
        )}
      </div>

      <button onClick={analyze} disabled={loading} style={{ background: 'var(--accent)', color: 'white' }}>
        {loading ? '분석 중...' : '분석 실행'}
      </button>

      {error && <div style={{ marginTop: '1rem', color: 'var(--error)' }}>{error}</div>}

      {result && (
        <div style={{ marginTop: '1.5rem', paddingTop: '1rem', borderTop: '1px solid var(--border)' }}>
          <h3>벤치마크 대비 성과</h3>
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(140px, 1fr))', gap: '0.75rem', marginBottom: '1rem' }}>
            <div style={{ padding: '0.5rem', background: 'var(--surface-hover)', borderRadius: 8 }}>
              <div style={{ fontSize: '0.75rem', color: 'var(--text-secondary)' }}>Alpha (%)</div>
              <div style={{ fontSize: '1.1rem', fontWeight: 600 }}>{result.metrics.alphaPct.toFixed(2)}</div>
            </div>
            <div style={{ padding: '0.5rem', background: 'var(--surface-hover)', borderRadius: 8 }}>
              <div style={{ fontSize: '0.75rem', color: 'var(--text-secondary)' }}>Beta</div>
              <div style={{ fontSize: '1.1rem', fontWeight: 600 }}>{result.metrics.beta.toFixed(2)}</div>
            </div>
            <div style={{ padding: '0.5rem', background: 'var(--surface-hover)', borderRadius: 8 }}>
              <div style={{ fontSize: '0.75rem', color: 'var(--text-secondary)' }}>초과수익률 (%)</div>
              <div style={{ fontSize: '1.1rem', fontWeight: 600 }}>{result.metrics.excessReturnPct.toFixed(2)}</div>
            </div>
            <div style={{ padding: '0.5rem', background: 'var(--surface-hover)', borderRadius: 8 }}>
              <div style={{ fontSize: '0.75rem', color: 'var(--text-secondary)' }}>추적오차 (%)</div>
              <div style={{ fontSize: '1.1rem', fontWeight: 600 }}>{result.metrics.trackingErrorPct.toFixed(2)}</div>
            </div>
            <div style={{ padding: '0.5rem', background: 'var(--surface-hover)', borderRadius: 8 }}>
              <div style={{ fontSize: '0.75rem', color: 'var(--text-secondary)' }}>Information Ratio</div>
              <div style={{ fontSize: '1.1rem', fontWeight: 600 }}>{result.metrics.informationRatio.toFixed(2)}</div>
            </div>
            <div style={{ padding: '0.5rem', background: 'var(--surface-hover)', borderRadius: 8 }}>
              <div style={{ fontSize: '0.75rem', color: 'var(--text-secondary)' }}>전략 MDD (%)</div>
              <div style={{ fontSize: '1.1rem', fontWeight: 600 }}>{result.metrics.strategyMaxDrawdownPct.toFixed(2)}</div>
            </div>
            <div style={{ padding: '0.5rem', background: 'var(--surface-hover)', borderRadius: 8 }}>
              <div style={{ fontSize: '0.75rem', color: 'var(--text-secondary)' }}>벤치마크 MDD (%)</div>
              <div style={{ fontSize: '1.1rem', fontWeight: 600 }}>{result.metrics.benchmarkMaxDrawdownPct.toFixed(2)}</div>
            </div>
          </div>

          {result.chartData.length > 0 && (
            <div style={{ marginTop: '1rem' }}>
              <h4>누적 수익률 vs 벤치마크</h4>
              <div style={{ width: '100%', height: 300 }}>
                <ResponsiveContainer>
                  <LineChart data={result.chartData} margin={{ top: 5, right: 5, left: 5, bottom: 5 }}>
                    <CartesianGrid strokeDasharray="3 3" stroke="#2a3142" />
                    <XAxis dataKey="timestamp" stroke="#8b949e" tick={{ fontSize: 10 }} tickFormatter={(v) => (v && v.length > 10 ? v.slice(0, 10) : v)} />
                    <YAxis stroke="#8b949e" tick={{ fontSize: 12 }} tickFormatter={(v) => v + '%'} />
                    <Tooltip
                      contentStyle={{ background: '#181c24', border: '1px solid #2a3142', borderRadius: 8 }}
                      formatter={(v: number) => [v?.toFixed(2) + '%', '']}
                      labelFormatter={(l) => l}
                    />
                    <Legend />
                    <Line
                      type="monotone"
                      dataKey="strategyCumulativeReturnPct"
                      name="전략"
                      stroke="#58a6ff"
                      strokeWidth={2}
                      dot={false}
                      isAnimationActive={false}
                    />
                    <Line
                      type="monotone"
                      dataKey="benchmarkCumulativeReturnPct"
                      name="벤치마크"
                      stroke="#7ee787"
                      strokeWidth={2}
                      dot={false}
                      isAnimationActive={false}
                    />
                  </LineChart>
                </ResponsiveContainer>
              </div>
            </div>
          )}
        </div>
      )}
    </div>
  );
}
