import { useState, useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { getStrategies, runBacktest } from '../api/backtestApi';

export function StrategyConfigPage() {
  const navigate = useNavigate();
  const [strategies, setStrategies] = useState([]);
  const [strategyType, setStrategyType] = useState('');
  const [params, setParams] = useState({});
  const [bars, setBars] = useState([]);
  const [config, setConfig] = useState({ initialCapital: 10000000, feeRate: 0.001, slippageRate: 0.0005 });
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);

  useEffect(() => {
    getStrategies()
      .then((res) => {
        const data = res?.data ?? [];
        setStrategies(data);
        if (data.length) setStrategyType((prev) => prev || data[0].id);
      })
      .catch((e) => setError(e?.response?.data?.message || e?.message || 'API 연결 실패. 백엔드(8080)가 실행 중인지 확인하세요.'));
  }, []);

  const handleAddSampleBars = () => {
    const sample = [];
    let price = 100;
    const base = new Date('2024-01-01');
    for (let i = 0; i < 100; i++) {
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

  const handleRun = async () => {
    if (!bars.length || !strategyType) {
      setError('전략과 데이터를 입력하세요.');
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const res = await runBacktest(
        { strategyType, params },
        bars.map((b) => ({ ...b, timestamp: b.timestamp?.replace('Z', '') || '2024-01-01T09:00:00' })),
        config
      );
      navigate('/result', { state: { singleResult: res.data } });
    } catch (e) {
      const msg = e.response?.data?.message ?? e.response?.data?.error ?? e.message;
      setError(msg || '백테스트 실행 실패');
    } finally {
      setLoading(false);
    }
  };

  const paramDefs = strategies.find((s) => s.id === strategyType)?.paramNames || [];

  return (
    <div style={{ padding: '2rem', maxWidth: 800 }}>
      <h1>전략 설정</h1>
      {error && <p style={{ color: 'red' }}>{error}</p>}

      <div style={{ marginBottom: '1rem' }}>
        <label>전략: </label>
        <select
          value={strategies.length ? strategyType : ''}
          onChange={(e) => setStrategyType(e.target.value)}
          disabled={!strategies.length}
        >
          {!strategies.length && <option value="">전략 로딩 중...</option>}
          {strategies.map((s) => (
            <option key={s.id} value={s.id}>{s.name}</option>
          ))}
        </select>
      </div>

      {paramDefs.map((name) => (
        <div key={name} style={{ marginBottom: '0.5rem' }}>
          <label>{name}: </label>
          <input
            type="number"
            step={name.includes('Pct') ? 0.01 : 1}
            value={params[name] ?? ''}
            onChange={(e) => setParams((p) => ({ ...p, [name]: parseFloat(e.target.value) || 0 }))}
          />
        </div>
      ))}

      <div style={{ marginTop: '1rem' }}>
        <button onClick={handleAddSampleBars}>샘플 데이터 생성 ({bars.length}개)</button>
      </div>

      <div style={{ marginTop: '1rem' }}>
        <button onClick={handleRun} disabled={loading}>
          {loading ? '실행 중...' : '백테스트 실행'}
        </button>
      </div>
    </div>
  );
}
