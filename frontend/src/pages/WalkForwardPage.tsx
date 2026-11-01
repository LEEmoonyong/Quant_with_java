import { useState, useEffect } from 'react';
import { api } from '../api';
import { generateSampleBars } from '../utils/sampleData';
import type { WalkForwardRequestDto, WalkForwardPeriodDto } from '../types';

export function WalkForwardPage() {
  const [userStrategies, setUserStrategies] = useState<{ id: string; name: string }[]>([]);
  const [strategyType, setStrategyType] = useState('MA_CROSSOVER'); // MA_CROSSOVER | RSI_OVERSOLD | BREAKOUT | BUILDER:id
  const [barCount, setBarCount] = useState(500);
  const [windowType, setWindowType] = useState('ROLLING');
  const [trainSize, setTrainSize] = useState(252);
  const [validationSize, setValidationSize] = useState(63);
  const [stepSize, setStepSize] = useState(63);
  const [loading, setLoading] = useState(false);
  const [periods, setPeriods] = useState<WalkForwardPeriodDto[]>([]);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    api.getUserStrategies().then((list) => setUserStrategies(list.map((s) => ({ id: s.id, name: s.name })))).catch(() => {});
  }, []);

  const paramGrid: Record<string, (number | string)[]> = {
    shortPeriod: [5, 10],
    longPeriod: [20, 30],
    stopLossPct: [0.05],
    takeProfitPct: [0.15],
  };
  if (strategyType !== 'MA_CROSSOVER') {
    delete paramGrid.shortPeriod;
    delete paramGrid.longPeriod;
    if (strategyType === 'RSI_OVERSOLD') Object.assign(paramGrid, { oversold: [30], overbought: [70] });
    if (strategyType === 'BREAKOUT') Object.assign(paramGrid, { lookbackPeriod: [20] });
  }
  const isBuilder = strategyType.startsWith('BUILDER:');

  const run = async () => {
    setLoading(true);
    setError(null);
    setPeriods([]);
    try {
      const bars = generateSampleBars(barCount);
      const [st, params] = isBuilder
        ? ['BUILDER', { strategyId: strategyType.slice(8) }]
        : [strategyType, undefined];
      const request: WalkForwardRequestDto = {
        strategyType: st,
        bars,
        config: { initialCapital: 10_000_000 },
        windowType,
        trainSize,
        validationSize,
        stepSize,
        paramGrid: isBuilder ? {} : paramGrid,
        params: params as Record<string, unknown> | undefined,
      };
      const res = await api.runWalkForward(request);
      setPeriods(res.periods || []);
    } catch (e) {
      setError(e instanceof Error ? e.message : '오류 발생');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="card">
      <h2>Walk-Forward 검증</h2>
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
          <input type="number" value={barCount} onChange={(e) => setBarCount(Number(e.target.value))} min={400} max={2000} />
        </div>
        <div><label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>윈도우</label>
          <select value={windowType} onChange={(e) => setWindowType(e.target.value)}>
            <option value="ROLLING">Rolling</option>
            <option value="EXPANDING">Expanding</option>
          </select>
        </div>
        <div><label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>학습 크기</label>
          <input type="number" value={trainSize} onChange={(e) => setTrainSize(Number(e.target.value))} min={50} />
        </div>
        <div><label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>검증 크기</label>
          <input type="number" value={validationSize} onChange={(e) => setValidationSize(Number(e.target.value))} min={10} />
        </div>
        <div><label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>스텝</label>
          <input type="number" value={stepSize} onChange={(e) => setStepSize(Number(e.target.value))} min={1} />
        </div>
      </div>
      <button onClick={run} disabled={loading} style={{ background: 'var(--accent)', color: 'white' }}>
        {loading ? '실행 중...' : '실행'}
      </button>
      {error && <div style={{ marginTop: '1rem', color: 'var(--error)' }}>{error}</div>}
      {periods.length > 0 && (
        <div style={{ marginTop: '1.5rem', paddingTop: '1rem', borderTop: '1px solid var(--border)' }}>
          <h3>구간별 결과</h3>
          <div style={{ display: 'flex', flexDirection: 'column', gap: '0.75rem' }}>
            {periods.map((p, i) => (
              <div key={i} style={{ padding: '0.75rem', background: 'var(--surface-hover)', borderRadius: 8 }}>
                <div><strong>Period {p.periodIndex}</strong></div>
                <div style={{ fontSize: '0.9rem', marginTop: 4 }}>
                  Train: 수익 {p.train.totalReturnPct.toFixed(2)}% | Sharpe {p.train.sharpeRatio.toFixed(2)} | MDD {p.train.maxDrawdownPct.toFixed(2)}%
                </div>
                <div style={{ fontSize: '0.9rem' }}>
                  Validation: 수익 {p.validation.totalReturnPct.toFixed(2)}% | Sharpe {p.validation.sharpeRatio.toFixed(2)} | MDD {p.validation.maxDrawdownPct.toFixed(2)}%
                </div>
                <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)', marginTop: 4 }}>Best: {p.bestParamsStr ?? (p.bestParams ? JSON.stringify(p.bestParams) : '-')}</div>
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  );
}
