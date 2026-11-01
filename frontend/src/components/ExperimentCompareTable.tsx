import { useState, useMemo } from 'react';
import type { SavedExperiment } from '../hooks/useExperimentStore';

type SortKey = keyof SavedExperiment | 'totalReturn' | 'maxDrawdown' | 'sharpeRatio' | 'tradeCount';
type SortDir = 'asc' | 'desc';

interface Props {
  experiments: SavedExperiment[];
  onRemove?: (id: string) => void;
}

export function ExperimentCompareTable({ experiments, onRemove }: Props) {
  const [sortKey, setSortKey] = useState<SortKey>('totalReturn');
  const [sortDir, setSortDir] = useState<SortDir>('desc');
  const [filterName, setFilterName] = useState('');
  const [filterStrategy, setFilterStrategy] = useState('');

  const handleSort = (key: SortKey) => {
    if (sortKey === key) {
      setSortDir((d) => (d === 'asc' ? 'desc' : 'asc'));
    } else {
      setSortKey(key);
      setSortDir('desc');
    }
  };

  const filtered = useMemo(() => {
    let list = experiments;
    if (filterName)
      list = list.filter((e) => e.name.toLowerCase().includes(filterName.toLowerCase()));
    if (filterStrategy)
      list = list.filter((e) =>
        e.strategyType.toLowerCase().includes(filterStrategy.toLowerCase())
      );
    return list;
  }, [experiments, filterName, filterStrategy]);

  const sorted = useMemo(() => {
    return [...filtered].sort((a, b) => {
      let av: number | string;
      let bv: number | string;
      if (sortKey === 'totalReturn' || sortKey === 'maxDrawdown' || sortKey === 'sharpeRatio' || sortKey === 'tradeCount') {
        av = a.result[sortKey] as number;
        bv = b.result[sortKey] as number;
      } else {
        av = String(a[sortKey as keyof SavedExperiment] ?? '');
        bv = String(b[sortKey as keyof SavedExperiment] ?? '');
      }
      const cmp =
        typeof av === 'number' && typeof bv === 'number' ? av - bv : String(av).localeCompare(String(bv));
      return sortDir === 'asc' ? cmp : -cmp;
    });
  }, [filtered, sortKey, sortDir]);

  if (experiments.length === 0) return null;

  const Th = ({ k, label }: { k: SortKey; label: string }) => (
    <th
      style={{ padding: 8, textAlign: 'left', cursor: 'pointer', userSelect: 'none' }}
      onClick={() => handleSort(k)}
    >
      {label} {sortKey === k && (sortDir === 'asc' ? '↑' : '↓')}
    </th>
  );

  return (
    <div>
      <h4 style={{ margin: '0 0 8px' }}>저장된 실험 비교</h4>
      <div style={{ display: 'flex', gap: 8, marginBottom: 8, flexWrap: 'wrap' }}>
        <input
          type="text"
          placeholder="이름 검색"
          value={filterName}
          onChange={(e) => setFilterName(e.target.value)}
          style={{ padding: '4px 8px', width: 140 }}
        />
        <input
          type="text"
          placeholder="전략 검색"
          value={filterStrategy}
          onChange={(e) => setFilterStrategy(e.target.value)}
          style={{ padding: '4px 8px', width: 140 }}
        />
      </div>
      <div style={{ overflowX: 'auto' }}>
        <table style={{ borderCollapse: 'collapse', width: '100%', fontSize: '0.85rem' }}>
          <thead>
            <tr style={{ borderBottom: '2px solid var(--border)' }}>
              <Th k="name" label="이름" />
              <Th k="strategyType" label="전략" />
              <Th k="totalReturn" label="수익률(%)" />
              <Th k="maxDrawdown" label="MDD(%)" />
              <Th k="sharpeRatio" label="샤프" />
              <Th k="tradeCount" label="거래수" />
              <Th k="createdAt" label="저장일시" />
              {onRemove && <th style={{ padding: 8, width: 60 }} />}
            </tr>
          </thead>
          <tbody>
            {sorted.map((e) => (
              <tr key={e.id} style={{ borderBottom: '1px solid var(--border)' }}>
                <td style={{ padding: 8 }}>{e.name}</td>
                <td style={{ padding: 8 }}>{e.strategyType}</td>
                <td
                  style={{
                    padding: 8,
                    color: e.result.totalReturn >= 0 ? 'var(--success)' : 'var(--error)',
                  }}
                >
                  {e.result.totalReturn >= 0 ? '+' : ''}
                  {e.result.totalReturn.toFixed(2)}%
                </td>
                <td style={{ padding: 8, color: 'var(--warning)' }}>
                  {e.result.maxDrawdown.toFixed(2)}%
                </td>
                <td style={{ padding: 8 }}>{e.result.sharpeRatio.toFixed(2)}</td>
                <td style={{ padding: 8 }}>{e.result.tradeCount}</td>
                <td style={{ padding: 8, fontSize: '0.8rem', color: 'var(--text-muted)' }}>
                  {new Date(e.createdAt).toLocaleString('ko-KR', {
                    dateStyle: 'short',
                    timeStyle: 'short',
                  })}
                </td>
                {onRemove && (
                  <td style={{ padding: 8 }}>
                    <button
                      onClick={() => onRemove(e.id)}
                      style={{ padding: '2px 6px', fontSize: '0.75rem' }}
                    >
                      삭제
                    </button>
                  </td>
                )}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <div style={{ marginTop: 8, fontSize: '0.8rem', color: 'var(--text-muted)' }}>
        총 {experiments.length}건 (필터 후 {sorted.length}건)
      </div>
    </div>
  );
}
