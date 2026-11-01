import { useState, useCallback, useEffect, useRef } from 'react';
import { api } from '../api';
import { MetricsCard } from '../components/MetricsCard';
import type { MultiSymbolBacktestResponseDto, SymbolInfo } from '../types';

const TIMEFRAME_OPTIONS = [
  { value: 'M1', label: '1분봉' }, { value: 'M5', label: '5분봉' }, { value: 'H1', label: '1시간봉' },
  { value: 'D1', label: '일봉' }, { value: 'W1', label: '주봉' }, { value: 'MN1', label: '월봉' },
];

function formatDate(d: Date): string {
  return d.toISOString().slice(0, 10);
}

export function MultiSymbolPage() {
  const [selectedSymbols, setSelectedSymbols] = useState<SymbolInfo[]>([]);
  const [symbolSearch, setSymbolSearch] = useState('');
  const [symbolSuggestions, setSymbolSuggestions] = useState<SymbolInfo[]>([]);
  const [showDropdown, setShowDropdown] = useState(false);
  const ref = useRef<HTMLDivElement>(null);
  const [timeframe, setTimeframe] = useState('D1');
  const today = formatDate(new Date());
  const oneYearAgo = formatDate(new Date(Date.now() - 365 * 24 * 60 * 60 * 1000));
  const [startDate, setStartDate] = useState(oneYearAgo);
  const [endDate, setEndDate] = useState(today);
  const [strategyType, setStrategyType] = useState('MA_CROSSOVER');
  const [params] = useState<Record<string, number>>({ shortPeriod: 5, longPeriod: 20 });
  const [loading, setLoading] = useState(false);
  const [result, setResult] = useState<MultiSymbolBacktestResponseDto | null>(null);
  const [error, setError] = useState<string | null>(null);

  const fetchSuggestions = useCallback(async (q: string) => {
    const list = q.trim() ? await api.searchSymbols(q) : await api.getSymbols();
    setSymbolSuggestions(list.slice(0, 20));
  }, []);

  useEffect(() => {
    const t = setTimeout(() => fetchSuggestions(symbolSearch), 200);
    return () => clearTimeout(t);
  }, [symbolSearch, fetchSuggestions]);

  useEffect(() => {
    const handler = (e: MouseEvent) => {
      if (ref.current && !ref.current.contains(e.target as Node)) setShowDropdown(false);
    };
    document.addEventListener('mousedown', handler);
    return () => document.removeEventListener('mousedown', handler);
  }, []);

  const addSymbol = (s: SymbolInfo) => {
    if (selectedSymbols.some((x) => x.ticker === s.ticker)) return;
    setSelectedSymbols((prev) => [...prev, s]);
    setSymbolSearch('');
    setShowDropdown(false);
  };

  const removeSymbol = (ticker: string) => {
    setSelectedSymbols((prev) => prev.filter((x) => x.ticker !== ticker));
  };

  const run = async () => {
    if (selectedSymbols.length === 0) {
      setError('종목을 1개 이상 선택해 주세요.');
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
      const res = await api.runMultiSymbolBacktest({
        symbols: selectedSymbols.map((s) => s.ticker),
        timeframe,
        startDate,
        endDate,
        strategy: { strategyType, params },
        config: { initialCapital: 10_000_000 },
      });
      setResult(res);
    } catch (e) {
      setError(e instanceof Error ? e.message : '오류 발생');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="card">
      <h2>멀티 종목 백테스트</h2>
      <p style={{ fontSize: '0.9rem', color: 'var(--text-muted)', marginBottom: '1rem' }}>
        동일 전략을 여러 종목에 적용한 결과를 한 번에 확인합니다.
      </p>

      <div ref={ref} style={{ marginBottom: '1rem' }}>
        <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>종목 선택</label>
        <input
          type="text"
          value={symbolSearch}
          onChange={(e) => { setSymbolSearch(e.target.value); setShowDropdown(true); }}
          onFocus={() => setShowDropdown(true)}
          placeholder="티커 또는 종목명 입력 (NASDAQ, NYSE 등)"
          style={{ width: 280, marginRight: 8 }}
        />
        {showDropdown && symbolSuggestions.length > 0 && (
          <ul style={{ position: 'absolute', margin: 0, padding: 0, listStyle: 'none', background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 4, maxHeight: 200, overflow: 'auto', zIndex: 10, width: 300 }}>
            {symbolSuggestions.map((s) => (
              <li key={s.ticker} style={{ padding: '8px 12px', cursor: 'pointer' }} onClick={() => addSymbol(s)}>
                <strong>{s.ticker}</strong> {s.name}{s.exchange ? ` (${s.exchange})` : ''}
              </li>
            ))}
          </ul>
        )}
        <div style={{ marginTop: 8, display: 'flex', flexWrap: 'wrap', gap: 6 }}>
          {selectedSymbols.map((s) => (
            <span key={s.ticker} style={{ display: 'inline-flex', alignItems: 'center', padding: '4px 10px', background: 'var(--surface-hover)', borderRadius: 6 }}>
              {s.ticker} <button type="button" onClick={() => removeSymbol(s.ticker)} style={{ marginLeft: 6, padding: '0 4px', fontSize: '0.85rem' }}>×</button>
            </span>
          ))}
        </div>
      </div>

      <div style={{ display: 'grid', gap: '1rem', gridTemplateColumns: 'repeat(auto-fill, minmax(160px, 1fr))', marginBottom: '1rem' }}>
        <div>
          <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>봉 타입</label>
          <select value={timeframe} onChange={(e) => setTimeframe(e.target.value)} style={{ width: '100%' }}>
            {TIMEFRAME_OPTIONS.map((o) => (
              <option key={o.value} value={o.value}>{o.label}</option>
            ))}
          </select>
        </div>
        <div>
          <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>시작일</label>
          <input type="date" value={startDate} onChange={(e) => setStartDate(e.target.value)} style={{ width: '100%' }} />
        </div>
        <div>
          <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>종료일</label>
          <input type="date" value={endDate} onChange={(e) => setEndDate(e.target.value)} style={{ width: '100%' }} />
        </div>
        <div>
          <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>전략</label>
          <select value={strategyType} onChange={(e) => setStrategyType(e.target.value)} style={{ width: '100%' }}>
            <option value="MA_CROSSOVER">MA Crossover</option>
            <option value="RSI_OVERSOLD">RSI</option>
            <option value="BREAKOUT">Breakout</option>
          </select>
        </div>
      </div>

      <div style={{ marginBottom: '1rem' }}>
        <button onClick={run} disabled={loading || selectedSymbols.length === 0} style={{ background: 'var(--accent)', color: 'white' }}>
          {loading ? '실행 중...' : '실행'}
        </button>
      </div>

      {error && <div style={{ color: 'var(--error)', marginBottom: '1rem' }}>{error}</div>}

      {result && (
        <div style={{ marginTop: '1.5rem', paddingTop: '1rem', borderTop: '1px solid var(--border)' }}>
          <h3>결과 요약</h3>
          <div style={{ display: 'grid', gap: '1rem', gridTemplateColumns: 'repeat(auto-fill, minmax(280px, 1fr))' }}>
            {result.results.map((r) => (
              <div key={r.marketContext?.symbol ?? r.strategyName} className="card" style={{ padding: '1rem' }}>
                <h4 style={{ margin: '0 0 0.5rem' }}>{r.marketContext?.symbol ?? '-'}</h4>
                {r.marketContext && (
                  <div style={{ fontSize: '0.85rem', color: 'var(--text-muted)', marginBottom: 8 }}>
                    {r.marketContext.timeframe} / {r.marketContext.loadedBarCount} bars
                  </div>
                )}
                <MetricsCard result={r} />
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  );
}
