import { useState, useEffect, useMemo } from 'react';
import { api } from '../api';
import { ExtendedMetricsCard } from '../components/ExtendedMetricsCard';
import { EquityChart } from '../components/EquityChart';
import { DrawdownChart } from '../components/charts/DrawdownChart';
import { MonthlyReturnHeatmap } from '../components/charts/MonthlyReturnHeatmap';
import { TradeTable } from '../components/TradeTable';
import { BenchmarkCompareSection } from '../components/BenchmarkCompareSection';
import { StrategyCompareChart } from '../components/compare/StrategyCompareChart';
import { StrategyCompareTable } from '../components/compare/StrategyCompareTable';
import { RiskReturnScatter } from '../components/compare/RiskReturnScatter';
import { CorrelationHeatmap } from '../components/analytics/CorrelationHeatmap';
import { SavedComparisonList } from '../components/compare/SavedComparisonList';
import { useComparisonStore } from '../hooks/useComparisonStore';
import type { BacktestCompareRequestDto, BacktestCompareResponseDto, BacktestResponseDto } from '../types';

const TIMEFRAME_OPTIONS = [
  { value: 'M1', label: '1분봉' }, { value: 'M5', label: '5분봉' }, { value: 'H1', label: '1시간봉' },
  { value: 'D1', label: '일봉' }, { value: 'W1', label: '주봉' }, { value: 'MN1', label: '월봉' },
];

function formatDate(d: Date): string {
  return d.toISOString().slice(0, 10);
}

function quickDateRange(months: number): { start: string; end: string } {
  const end = new Date();
  const start = new Date();
  start.setMonth(start.getMonth() - months);
  return { start: formatDate(start), end: formatDate(end) };
}

export function ComparePage() {
  const { comparisons, addComparison, removeComparison, clearAll: clearComparisons } = useComparisonStore();
  const [userStrategies, setUserStrategies] = useState<{ id: string; name: string }[]>([]);
  const [saveTitle, setSaveTitle] = useState('');
  const [showSaveDialog, setShowSaveDialog] = useState(false);
  const [selected, setSelected] = useState<Set<string>>(new Set());

  useEffect(() => {
    api.getUserStrategies().then((list) => setUserStrategies(list.map((s) => ({ id: s.id, name: s.name })))).catch(() => {});
  }, []);

  const [timeframe, setTimeframe] = useState('D1');
  const today = formatDate(new Date());
  const oneYearAgo = formatDate(new Date(Date.now() - 365 * 24 * 60 * 60 * 1000));
  const [startDate, setStartDate] = useState(oneYearAgo);
  const [endDate, setEndDate] = useState(today);

  const [loading, setLoading] = useState(false);
  const [result, setResult] = useState<BacktestCompareResponseDto | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [expandedStrategy, setExpandedStrategy] = useState<string | null>(null);
  const [overlayMode, setOverlayMode] = useState<'normalized' | 'raw' | 'drawdown'>('normalized');

  const toggle = (id: string) => {
    setSelected((s) => {
      const next = new Set(s);
      if (next.has(id)) next.delete(id);
      else next.add(id);
      return next;
    });
  };

  const run = async () => {
    if (new Date(startDate) > new Date(endDate)) {
      setError('시작일이 종료일보다 늦습니다.');
      return;
    }
    setLoading(true);
    setError(null);
    setResult(null);
    try {
      const strategies = Array.from(selected).map((strategyId) => ({
        strategyType: 'BUILDER',
        params: { strategyId } as Record<string, unknown>,
      }));
      const request: BacktestCompareRequestDto = {
        strategies,
        config: { initialCapital: 10_000_000 },
        timeframe,
        startDate,
        endDate,
      };
      const res = await api.runCompare(request);
      setResult(res);
    } catch (e) {
      setError(e instanceof Error ? e.message : '오류 발생');
    } finally {
      setLoading(false);
    }
  };

  const openSaveDialog = () => {
    if (!result) return;
    const names = result.results
      .filter((r) => r.equityCurve && r.equityCurve.length > 0)
      .map((r) => r.strategyName);
    setSaveTitle(names.join(' vs '));
    setShowSaveDialog(true);
  };

  const saveComparison = () => {
    if (!result || !saveTitle.trim()) return;
    const validRes = result.results.filter((r) => r.equityCurve && r.equityCurve.length > 0);
    addComparison({
      title: saveTitle.trim(),
      results: validRes,
      strategyNames: validRes.map((r) => r.strategyName),
      metadata: {
        timeframe,
        startDate,
        endDate,
        initialCapital: 10_000_000,
      },
    });
    setShowSaveDialog(false);
    setSaveTitle('');
  };

  const validResults = useMemo(() => {
    if (!result) return [];
    return result.results.filter((r) => r.equityCurve && r.equityCurve.length > 0);
  }, [result]);

  const errorResults = useMemo(() => {
    if (!result) return [];
    return result.results.filter((r) => !r.equityCurve || r.equityCurve.length === 0);
  }, [result]);

  return (
    <div className="card">
      <h2>전략 비교</h2>
      <p style={{ fontSize: '0.9rem', color: 'var(--text-muted)', marginBottom: '1rem' }}>
        여러 전략을 같은 기간으로 비교합니다. 각 전략은 저장된 종목/Virtual ETF를 자동 사용합니다.
      </p>

      <div style={{ marginBottom: '1rem' }}>
        <div style={{ fontSize: '0.85rem', marginBottom: 4 }}>비교할 전략</div>
        <div style={{ display: 'flex', gap: '0.5rem', flexWrap: 'wrap', alignItems: 'center' }}>
          {userStrategies.length === 0 && (
            <div style={{ fontSize: '0.85rem', color: 'var(--text-muted)' }}>
              등록된 전략이 없습니다. Strategy Builder에서 먼저 전략을 만들어 주세요.
            </div>
          )}
          {userStrategies.map((s) => (
            <label key={s.id} style={{ display: 'flex', alignItems: 'center', gap: 4, padding: '4px 8px', background: selected.has(s.id) ? 'var(--surface-hover)' : 'transparent', borderRadius: 4 }}>
              <input type="checkbox" checked={selected.has(s.id)} onChange={() => toggle(s.id)} />
              <span style={{ fontSize: '0.85rem' }}>{s.name}</span>
            </label>
          ))}
        </div>
      </div>

      <div style={{ display: 'grid', gap: '1rem', gridTemplateColumns: 'repeat(auto-fill, minmax(180px, 1fr))', marginBottom: '1rem' }}>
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
        <div style={{ display: 'flex', alignItems: 'flex-end', gap: 4, flexWrap: 'wrap' }}>
          {[
            { months: 1, label: '1개월' },
            { months: 3, label: '3개월' },
            { months: 6, label: '6개월' },
            { months: 12, label: '1년' },
            { months: 36, label: '3년' },
            { months: 60, label: '5년' },
          ].map(({ months, label }) => (
            <button key={months} type="button" onClick={() => { const r = quickDateRange(months); setStartDate(r.start); setEndDate(r.end); }} style={{ background: 'var(--surface-hover)', padding: '6px 10px', fontSize: '0.85rem' }}>{label}</button>
          ))}
        </div>
      </div>

      <div style={{ marginTop: '1rem', display: 'flex', gap: '0.5rem', flexWrap: 'wrap' }}>
        <button onClick={run} disabled={loading || selected.size === 0} style={{ background: 'var(--accent)', color: 'white' }}>
          {loading ? '실행 중...' : '비교 실행'}
        </button>
      </div>

      {error && <div style={{ marginTop: '1rem', color: 'var(--error)' }}>{error}</div>}

      {result && (
        <div style={{ marginTop: '1.5rem', paddingTop: '1rem', borderTop: '1px solid var(--border)' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 8, marginBottom: '1rem' }}>
            <h3 style={{ margin: 0 }}>비교 결과 ({validResults.length}개 전략)</h3>
            <div style={{ display: 'flex', gap: 8, alignItems: 'center' }}>
              {showSaveDialog ? (
                <div style={{ display: 'flex', gap: 6, alignItems: 'center' }}>
                  <input
                    type="text"
                    value={saveTitle}
                    onChange={(e) => setSaveTitle(e.target.value)}
                    placeholder="비교 제목 입력"
                    onKeyDown={(e) => { if (e.key === 'Enter') saveComparison(); if (e.key === 'Escape') setShowSaveDialog(false); }}
                    autoFocus
                    style={{
                      padding: '5px 10px', width: 260, fontSize: '0.85rem',
                      borderRadius: 6, border: '1px solid var(--border)',
                      background: 'var(--surface)', color: 'inherit',
                    }}
                  />
                  <button
                    onClick={saveComparison}
                    disabled={!saveTitle.trim()}
                    style={{ background: 'var(--accent)', color: 'white', padding: '5px 12px', fontSize: '0.85rem' }}
                  >
                    저장
                  </button>
                  <button
                    onClick={() => setShowSaveDialog(false)}
                    style={{ background: 'var(--surface-hover)', padding: '5px 12px', fontSize: '0.85rem' }}
                  >
                    취소
                  </button>
                </div>
              ) : (
                <button onClick={openSaveDialog} style={{ background: 'var(--surface-hover)' }}>
                  비교 결과 저장
                </button>
              )}
            </div>
          </div>

          {errorResults.length > 0 && (
            <div style={{ marginBottom: '1rem', padding: '0.75rem', background: 'rgba(248,81,73,0.1)', border: '1px solid var(--error)', borderRadius: 6 }}>
              <div style={{ fontWeight: 600, marginBottom: 4 }}>⚠️ 실행 실패한 전략 ({errorResults.length})</div>
              {errorResults.map((r) => (
                <div key={r.strategyName} style={{ fontSize: '0.85rem', color: 'var(--text-muted)' }}>{r.strategyName}</div>
              ))}
            </div>
          )}

          {validResults.length > 0 && (
            <>
              <div className="card" style={{ marginBottom: '1rem' }}>
                <h4 style={{ marginTop: 0 }}>종합 메트릭 비교</h4>
                <StrategyCompareTable results={validResults} />
              </div>

              <div className="card" style={{ marginBottom: '1rem' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 8, flexWrap: 'wrap', gap: 8 }}>
                  <h4 style={{ margin: 0 }}>자산곡선 비교</h4>
                  <div style={{ display: 'flex', gap: 4 }}>
                    {([
                      { v: 'normalized', label: '정규화(시작=100)' },
                      { v: 'raw', label: '원본' },
                      { v: 'drawdown', label: '드로다운' },
                    ] as const).map(({ v, label }) => (
                      <button
                        key={v}
                        onClick={() => setOverlayMode(v)}
                        style={{
                          padding: '4px 10px',
                          fontSize: '0.8rem',
                          background: overlayMode === v ? 'var(--accent)' : 'var(--surface-hover)',
                          color: overlayMode === v ? 'white' : 'inherit',
                        }}
                      >
                        {label}
                      </button>
                    ))}
                  </div>
                </div>
                <StrategyCompareChart results={validResults} mode={overlayMode} />
              </div>

              {validResults.length >= 2 && (
                <div className="card" style={{ marginBottom: '1rem' }}>
                  <h4 style={{ marginTop: 0 }}>위험·수익률 산점도</h4>
                  <RiskReturnScatter results={validResults} />
                </div>
              )}

              {validResults.length >= 2 && (
                <div className="card" style={{ marginBottom: '1rem' }}>
                  <h4 style={{ marginTop: 0 }}>상관관계 히트맵</h4>
                  <CorrelationHeatmap results={validResults} />
                </div>
              )}

              <div style={{ display: 'flex', flexDirection: 'column', gap: '1rem' }}>
                {validResults.map((r) => (
                  <div key={r.strategyName} style={{ padding: '1rem', background: 'var(--surface-hover)', borderRadius: 8 }}>
                    <button
                      style={{ width: '100%', textAlign: 'left', background: 'none', border: 'none', color: 'inherit', padding: 0, marginBottom: 8 }}
                      onClick={() => setExpandedStrategy(expandedStrategy === r.strategyName ? null : r.strategyName)}
                    >
                      <h4 style={{ margin: 0 }}>
                        {r.strategyName} {expandedStrategy === r.strategyName ? '▼' : '▶'}
                        <span style={{ fontSize: '0.8rem', fontWeight: 400, color: 'var(--text-muted)', marginLeft: 8 }}>
                          {r.marketContext ? `${r.marketContext.symbol} · ${r.marketContext.dataSource}` : ''}
                        </span>
                      </h4>
                    </button>
                    {expandedStrategy === r.strategyName && (
                      <StrategyDetail result={r} />
                    )}
                  </div>
                ))}
              </div>
            </>
          )}
        </div>
      )}

      {comparisons.length > 0 && (
        <div style={{ marginTop: '2rem', paddingTop: '1rem', borderTop: '1px solid var(--border)' }} className="card">
          <SavedComparisonList
            comparisons={comparisons}
            onRemove={removeComparison}
            onClearAll={clearComparisons}
          />
        </div>
      )}
    </div>
  );
}

function StrategyDetail({ result }: { result: BacktestResponseDto }) {
  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '1rem' }}>
      {result.extendedMetrics && <ExtendedMetricsCard extended={result.extendedMetrics} />}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(300px, 1fr))', gap: '1rem' }}>
        {result.equityCurve?.length ? (
          <div>
            <h4 style={{ marginBottom: 4 }}>자산곡선</h4>
            <EquityChart equityCurve={result.equityCurve} />
          </div>
        ) : null}
        {result.equityCurve?.length ? (
          <div>
            <DrawdownChart equityCurve={result.equityCurve} />
          </div>
        ) : null}
      </div>
      {result.extendedMetrics?.monthlyReturns && Object.keys(result.extendedMetrics.monthlyReturns).length > 0 && (
        <div className="card">
          <MonthlyReturnHeatmap monthlyReturns={result.extendedMetrics.monthlyReturns} />
        </div>
      )}
      {result.trades && result.trades.length > 0 && (
        <div>
          <TradeTable trades={result.trades} title={`${result.strategyName} 거래 내역`} />
        </div>
      )}
      {result.equityCurve && result.equityCurve.length > 0 && (
        <BenchmarkCompareSection result={result} />
      )}
    </div>
  );
}
