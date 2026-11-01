import { VALUATION_METRICS, VALUATION_OPERATORS, SORT_DIRECTIONS, NULL_HANDLINGS } from '../../config/valuationSchema';
import type { ValuationFilterItem, ValuationOperator } from '../../types';

interface ValuationFilterCardProps {
  filter: ValuationFilterItem;
  onChange: (f: ValuationFilterItem) => void;
  onRemove: () => void;
}

function summaryText(f: ValuationFilterItem): string {
  const metric = VALUATION_METRICS.find((m) => m.id === f.metric)?.label ?? f.metric;
  if (f.operator === 'between') {
    const min = f.minValue ?? '';
    const max = f.maxValue ?? '';
    return `${metric} between ${min} and ${max}`;
  }
  if (f.operator === 'topN') return `${metric} top ${f.rankN ?? 'N'}`;
  if (f.operator === 'bottomN') return `${metric} bottom ${f.rankN ?? 'N'}`;
  return `${metric} ${f.operator} ${f.value ?? ''}`;
}

export function ValuationFilterCard({ filter, onChange, onRemove }: ValuationFilterCardProps) {
  const op = filter.operator as ValuationOperator;
  const isBetween = op === 'between';
  const isRank = op === 'topN' || op === 'bottomN';
  const needsValue = !isBetween && !isRank;

  const update = (patch: Partial<ValuationFilterItem>) => {
    onChange({ ...filter, ...patch });
  };

  return (
    <div style={{ padding: '0.75rem', background: 'var(--surface-hover)', borderRadius: 8, marginBottom: 8 }}>
      <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)', marginBottom: 6 }}>{summaryText(filter)}</div>
      <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8, alignItems: 'center' }}>
        <select
          value={filter.metric}
          onChange={(e) => update({ metric: e.target.value })}
          style={{ minWidth: 160 }}
        >
          {VALUATION_METRICS.map((m) => (
            <option key={m.id} value={m.id}>{m.label}</option>
          ))}
        </select>
        <select
          value={filter.operator}
          onChange={(e) => update({ operator: e.target.value as ValuationOperator })}
          style={{ minWidth: 100 }}
        >
          {VALUATION_OPERATORS.map((o) => (
            <option key={o.value} value={o.value}>{o.label}</option>
          ))}
        </select>
        {needsValue && (
          <input
            type="number"
            value={filter.value ?? ''}
            onChange={(e) => update({ value: e.target.value === '' ? undefined : Number(e.target.value) })}
            placeholder="값"
            style={{ width: 80 }}
            step="any"
          />
        )}
        {isBetween && (
          <>
            <input
              type="number"
              value={filter.minValue ?? ''}
              onChange={(e) => update({ minValue: e.target.value === '' ? undefined : Number(e.target.value) })}
              placeholder="최소"
              style={{ width: 80 }}
              step="any"
            />
            <span>~</span>
            <input
              type="number"
              value={filter.maxValue ?? ''}
              onChange={(e) => update({ maxValue: e.target.value === '' ? undefined : Number(e.target.value) })}
              placeholder="최대"
              style={{ width: 80 }}
              step="any"
            />
          </>
        )}
        {isRank && (
          <input
            type="number"
            value={filter.rankN ?? ''}
            onChange={(e) => update({ rankN: e.target.value === '' ? undefined : Number(e.target.value) })}
            placeholder="N"
            min={1}
            style={{ width: 60 }}
          />
        )}
        <select
          value={filter.sortDirection ?? 'asc'}
          onChange={(e) => update({ sortDirection: e.target.value as 'asc' | 'desc' })}
          style={{ minWidth: 90 }}
          title="정렬 방향"
        >
          {SORT_DIRECTIONS.map((d) => (
            <option key={d.value} value={d.value}>{d.label}</option>
          ))}
        </select>
        <select
          value={filter.nullHandling ?? 'exclude'}
          onChange={(e) => update({ nullHandling: e.target.value as ValuationFilterItem['nullHandling'] })}
          style={{ minWidth: 90 }}
          title="null 처리"
        >
          {NULL_HANDLINGS.map((n) => (
            <option key={n.value} value={n.value}>{n.label}</option>
          ))}
        </select>
        <input
          type="number"
          value={filter.weight ?? ''}
          onChange={(e) => update({ weight: e.target.value === '' ? undefined : Number(e.target.value) })}
          placeholder="가중치"
          style={{ width: 70 }}
          step="any"
          title="가중치 (선택)"
        />
        <label style={{ display: 'flex', alignItems: 'center', gap: 4, marginLeft: 8 }}>
          <input
            type="checkbox"
            checked={filter.enabled}
            onChange={(e) => update({ enabled: e.target.checked })}
          />
          <span style={{ fontSize: '0.85rem' }}>활성</span>
        </label>
        <button type="button" onClick={onRemove} style={{ marginLeft: 'auto', padding: '2px 8px', fontSize: '0.8rem' }}>삭제</button>
      </div>
    </div>
  );
}
