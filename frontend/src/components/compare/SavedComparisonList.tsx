import { useState } from 'react';
import type { SavedComparison } from '../../hooks/useComparisonStore';
import { StrategyCompareTable } from './StrategyCompareTable';
import { StrategyCompareChart } from './StrategyCompareChart';
import { RiskReturnScatter } from './RiskReturnScatter';

interface Props {
  comparisons: SavedComparison[];
  onRemove: (id: string) => void;
  onClearAll: () => void;
}

export function SavedComparisonList({ comparisons, onRemove, onClearAll }: Props) {
  const [expandedId, setExpandedId] = useState<string | null>(null);
  const [chartMode, setChartMode] = useState<'normalized' | 'raw' | 'drawdown'>('normalized');

  if (comparisons.length === 0) return null;

  return (
    <div>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 12 }}>
        <h4 style={{ margin: 0 }}>저장된 전략 비교</h4>
        <button onClick={onClearAll} style={{ fontSize: '0.85rem', padding: '4px 10px' }}>전체 삭제</button>
      </div>

      <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
        {[...comparisons].reverse().map((comp) => {
          const isExpanded = expandedId === comp.id;
          const validResults = comp.results.filter((r) => r.equityCurve && r.equityCurve.length > 0);

          return (
            <div
              key={comp.id}
              style={{
                background: 'var(--surface)',
                border: '1px solid var(--border)',
                borderRadius: 8,
                overflow: 'hidden',
              }}
            >
              {/* Header row */}
              <div
                style={{
                  display: 'flex',
                  alignItems: 'center',
                  gap: 8,
                  padding: '10px 14px',
                  cursor: 'pointer',
                  userSelect: 'none',
                }}
                onClick={() => setExpandedId(isExpanded ? null : comp.id)}
              >
                <span style={{ fontSize: '0.85rem', color: 'var(--text-muted)' }}>
                  {isExpanded ? '▼' : '▶'}
                </span>
                <span style={{ fontWeight: 600, flex: 1, fontSize: '0.9rem' }}>
                  {comp.title}
                </span>
                <span style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>
                  {comp.strategyNames.length}개 전략
                </span>
                <span style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>
                  {comp.metadata.startDate} ~ {comp.metadata.endDate}
                </span>
                <span style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>
                  {new Date(comp.createdAt).toLocaleString('ko-KR', { dateStyle: 'short', timeStyle: 'short' })}
                </span>
                <button
                  onClick={(e) => { e.stopPropagation(); onRemove(comp.id); }}
                  style={{ padding: '2px 8px', fontSize: '0.75rem', background: 'var(--surface-hover)', border: '1px solid var(--border)', borderRadius: 4 }}
                >
                  삭제
                </button>
              </div>

              {/* Expanded comparison results */}
              {isExpanded && validResults.length > 0 && (
                <div style={{ padding: '0 14px 14px', borderTop: '1px solid var(--border)' }}>
                  {/* Strategy name chips */}
                  <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap', margin: '12px 0 16px' }}>
                    {comp.strategyNames.map((name, i) => (
                      <span
                        key={i}
                        style={{
                          padding: '3px 10px',
                          borderRadius: 12,
                          background: 'var(--surface-hover)',
                          fontSize: '0.8rem',
                          fontWeight: 500,
                        }}
                      >
                        {name}
                      </span>
                    ))}
                    {comp.metadata.symbol && (
                      <span style={{
                        padding: '3px 10px',
                        borderRadius: 12,
                        background: 'var(--accent)',
                        color: 'white',
                        fontSize: '0.8rem',
                      }}>
                        {comp.metadata.symbol}
                      </span>
                    )}
                  </div>

                  {/* Metrics table */}
                  <div style={{ marginBottom: 16 }}>
                    <h5 style={{ margin: '0 0 8px', fontSize: '0.85rem' }}>종합 메트릭 비교</h5>
                    <StrategyCompareTable results={validResults} />
                  </div>

                  {/* Equity curve chart */}
                  <div style={{ marginBottom: 16 }}>
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 8 }}>
                      <h5 style={{ margin: 0, fontSize: '0.85rem' }}>자산곡선 비교</h5>
                      <div style={{ display: 'flex', gap: 4 }}>
                        {([
                          { v: 'normalized' as const, label: '정규화' },
                          { v: 'raw' as const, label: '원본' },
                          { v: 'drawdown' as const, label: '드로다운' },
                        ]).map(({ v, label }) => (
                          <button
                            key={v}
                            onClick={() => setChartMode(v)}
                            style={{
                              padding: '3px 8px', fontSize: '0.75rem', borderRadius: 4,
                              background: chartMode === v ? 'var(--accent)' : 'var(--surface-hover)',
                              color: chartMode === v ? 'white' : 'inherit',
                              border: 'none', cursor: 'pointer',
                            }}
                          >
                            {label}
                          </button>
                        ))}
                      </div>
                    </div>
                    <StrategyCompareChart results={validResults} mode={chartMode} />
                  </div>

                  {/* Risk/Return scatter */}
                  {validResults.length >= 2 && (
                    <div>
                      <h5 style={{ margin: '0 0 8px', fontSize: '0.85rem' }}>위험·수익률 산점도</h5>
                      <RiskReturnScatter results={validResults} />
                    </div>
                  )}
                </div>
              )}

              {isExpanded && validResults.length === 0 && (
                <div style={{ padding: '12px 14px', borderTop: '1px solid var(--border)', color: 'var(--text-muted)', fontSize: '0.85rem' }}>
                  유효한 비교 결과가 없습니다.
                </div>
              )}
            </div>
          );
        })}
      </div>

      <div style={{ marginTop: 8, fontSize: '0.8rem', color: 'var(--text-muted)' }}>
        총 {comparisons.length}건 저장됨
      </div>
    </div>
  );
}
