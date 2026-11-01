import { useState, useEffect } from 'react';
import { api } from '../api';
import { generateSampleBars, DEFAULT_BAR_COUNT } from '../utils/sampleData';
import type { OptimizationRequestDto, OptimizationRunDto } from '../types';
import { OverfittingPanel } from '../components/analytics/OverfittingPanel';

export function OptimizationPage() {
  const [userStrategies, setUserStrategies] = useState<{ id: string; name: string }[]>([]);
  const [strategyType, setStrategyType] = useState('MA_CROSSOVER'); // MA_CROSSOVER | RSI_OVERSOLD | BREAKOUT | BUILDER:id
  const [barCount, setBarCount] = useState(DEFAULT_BAR_COUNT);
  const [searchType, setSearchType] = useState<'GRID' | 'RANDOM'>('GRID');
  const [randomTrials, setRandomTrials] = useState(50);
  const [topN, setTopN] = useState(5);
  const [trainRatio, setTrainRatio] = useState(0.7);
  const [loading, setLoading] = useState(false);
  const [results, setResults] = useState<OptimizationRunDto[]>([]);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    api.getUserStrategies().then((list) => setUserStrategies(list.map((s) => ({ id: s.id, name: s.name })))).catch(() => {});
  }, []);

  const paramGrid: Record<string, (number | string)[]> = {
    shortPeriod: [5, 10, 15],
    longPeriod: [20, 30, 40],
    stopLossPct: [0.03, 0.05, 0.08],
    takeProfitPct: [0.1, 0.15],
  };
  if (strategyType === 'RSI_OVERSOLD') {
    Object.assign(paramGrid, { oversold: [25, 30, 35], overbought: [65, 70, 75] });
    delete paramGrid.shortPeriod;
    delete paramGrid.longPeriod;
  }
  if (strategyType === 'BREAKOUT') {
    Object.assign(paramGrid, { lookbackPeriod: [15, 20, 25] });
    delete paramGrid.shortPeriod;
    delete paramGrid.longPeriod;
  }
  const isBuilder = strategyType.startsWith('BUILDER:');

  const run = async () => {
    setLoading(true);
    setError(null);
    setResults([]);
    try {
      const bars = generateSampleBars(barCount);
      const [st, params] = isBuilder
        ? ['BUILDER', { strategyId: strategyType.slice(8) }]
        : [strategyType, undefined];
      const request: OptimizationRequestDto = {
        strategyType: st,
        bars,
        config: { initialCapital: 10_000_000 },
        searchType,
        randomTrials: searchType === 'RANDOM' ? randomTrials : undefined,
        topN,
        trainRatio,
        paramGrid: isBuilder ? {} : paramGrid,
        params: params as Record<string, unknown> | undefined,
      };
      const res = await api.runOptimization(request);
      setResults(res.results || []);
    } catch (e) {
      setError(e instanceof Error ? e.message : '오류 발생');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="card">
      <h2>파라미터 최적화</h2>
      <div style={{ display: 'flex', gap: '1rem', flexWrap: 'wrap', marginBottom: '1rem' }}>
        <div><label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>전략</label>
          <select value={strategyType} onChange={(e) => setStrategyType(e.target.value)}>
            <option value="MA_CROSSOVER">MA Crossover</option>
            <option value="RSI_OVERSOLD">RSI Oversold</option>
            <option value="BREAKOUT">Breakout</option>
            {userStrategies.length > 0 && (
              <optgroup label="사용자 전략">
                {userStrategies.map((s) => (
                  <option key={s.id} value={`BUILDER:${s.id}`}>{s.name}</option>
                ))}
              </optgroup>
            )}
          </select>
        </div>
        <div><label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>봉 개수</label>
          <input type="number" value={barCount} onChange={(e) => setBarCount(Number(e.target.value))} min={100} max={2000} />
        </div>
        <div><label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>탐색</label>
          <select value={searchType} onChange={(e) => setSearchType(e.target.value as 'GRID' | 'RANDOM')}>
            <option value="GRID">Grid</option>
            <option value="RANDOM">Random</option>
          </select>
        </div>
        {searchType === 'RANDOM' && (
          <div><label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>시도 수</label>
            <input type="number" value={randomTrials} onChange={(e) => setRandomTrials(Number(e.target.value))} min={10} max={500} />
          </div>
        )}
        <div><label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>Top N</label>
          <input type="number" value={topN} onChange={(e) => setTopN(Number(e.target.value))} min={1} max={50} />
        </div>
        <div><label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>Train 비율</label>
          <input type="number" value={trainRatio} onChange={(e) => setTrainRatio(Number(e.target.value))} min={0} max={1} step={0.1} />
        </div>
      </div>
      <button onClick={run} disabled={loading} style={{ background: 'var(--accent)', color: 'white' }}>
        {loading ? '최적화 중...' : '실행'}
      </button>
      {error && <div style={{ marginTop: '1rem', color: 'var(--error)' }}>{error}</div>}
      {results.length > 0 && (
        <div style={{ marginTop: '1.5rem', paddingTop: '1rem', borderTop: '1px solid var(--border)' }}>
          {results.length >= 2 && (
            <div style={{ background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, padding: '12px 14px', marginBottom: '1.25rem' }}>
              <OverfittingPanel results={results} />
            </div>
          )}
          <h3>결과 (상위 {results.length}개)</h3>
          <div style={{ display: 'flex', flexDirection: 'column', gap: '0.75rem' }}>
            {results.map((r, i) => (
              <div key={i} style={{ padding: '0.75rem', background: 'var(--surface-hover)', borderRadius: 8 }}>
                <div><strong>#{i + 1}</strong> {JSON.stringify(r.params)}</div>
                <div style={{ fontSize: '0.9rem', marginTop: 4 }}>
                  IS: 수익 {r.inSample.totalReturnPct.toFixed(2)}% | Sharpe {r.inSample.sharpeRatio.toFixed(2)} | MDD {r.inSample.maxDrawdownPct.toFixed(2)}%
                  {r.outOfSample && (
                    <> | OOS: 수익 {r.outOfSample.totalReturnPct.toFixed(2)}% | Sharpe {r.outOfSample.sharpeRatio.toFixed(2)}</>
                  )}
                </div>
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  );
}
