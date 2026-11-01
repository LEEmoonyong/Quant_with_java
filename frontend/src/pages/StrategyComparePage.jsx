import { useState, useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { getStrategies, runCompare } from '../api/backtestApi';

export function StrategyComparePage() {
  const navigate = useNavigate();
  const [strategies, setStrategies] = useState([]);
  const [selected, setSelected] = useState([]);
  const [bars, setBars] = useState([]);
  const [config, setConfig] = useState({ initialCapital: 10000000 });
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);

  useEffect(() => {
    getStrategies()
      .then((res) => setStrategies(res?.data ?? []))
      .catch((e) => setError(e?.response?.data?.message || e?.message || 'API 연결 실패. 백엔드(8080)가 실행 중인지 확인하세요.'));
  }, []);

  const handleAddSampleBars = () => {
    const sample = [];
    let price = 100;
    const base = new Date('2024-01-01');
    for (let i = 0; i < 200; i++) {
      const change = (Math.random() - 0.48) * 2;
      const open = price;
      price = price * (1 + change / 100);
      const d = new Date(base);
      d.setDate(d.getDate() + i);
      sample.push({
        timestamp: d.toISOString().slice(0, 19),
        open, high: Math.max(open, price) * 1.01, low: Math.min(open, price) * 0.99, close: price, volume: 1000000
      });
    }
    setBars(sample);
  };

  const toggleStrategy = (s) => {
    const def = { MA_CROSSOVER: { shortPeriod: 5, longPeriod: 20, stopLossPct: 0.05, takeProfitPct: 0.15 },
      RSI_OVERSOLD: { oversold: 30, overbought: 70, stopLossPct: 0.05, takeProfitPct: 0.1 },
      BREAKOUT: { lookbackPeriod: 20, stopLossPct: 0.05, takeProfitPct: 0.15 } };
    if (selected.some((x) => x.strategyType === s.id)) {
      setSelected((prev) => prev.filter((x) => x.strategyType !== s.id));
    } else {
      setSelected((prev) => [...prev, { strategyType: s.id, params: def[s.id] || {} }]);
    }
  };

  const handleCompare = async () => {
    if (!selected.length || !bars.length) {
      setError('전략과 데이터를 선택하세요.');
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const res = await runCompare(
        selected,
        bars.map((b) => ({ ...b, timestamp: b.timestamp?.replace('Z', '') || '2024-01-01T09:00:00' })),
        config
      );
      navigate('/result', { state: { compareResults: res.data.results } });
    } catch (e) {
      const msg = e.response?.data?.message ?? e.response?.data?.error ?? e.message;
      setError(msg || '전략 비교 실패');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div style={{ padding: '2rem', maxWidth: 800 }}>
      <h1>전략 비교</h1>
      {error && <p style={{ color: 'red' }}>{error}</p>}

      <div style={{ marginBottom: '1rem' }}>
        <strong>비교할 전략 선택:</strong>
        {strategies.map((s) => (
          <label key={s.id} style={{ display: 'block', marginTop: 4 }}>
            <input
              type="checkbox"
              checked={selected.some((x) => x.strategyType === s.id)}
              onChange={() => toggleStrategy(s)}
            />
            {s.name}
          </label>
        ))}
      </div>

      <div style={{ marginTop: '1rem' }}>
        <button onClick={handleAddSampleBars}>샘플 데이터 생성 ({bars.length}개)</button>
      </div>

      <div style={{ marginTop: '1rem' }}>
        <button onClick={handleCompare} disabled={loading || !selected.length}>
          {loading ? '비교 중...' : '전략 비교 실행'}
        </button>
      </div>
    </div>
  );
}
