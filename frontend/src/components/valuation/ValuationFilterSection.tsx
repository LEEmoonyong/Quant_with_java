import { ValuationFilterCard } from './ValuationFilterCard';
import { getDefaultValuationFilter } from '../../config/valuationSchema';
import type { ValuationFilterItem, ValuationCombine } from '../../types';

interface ValuationFilterSectionProps {
  filters: ValuationFilterItem[];
  combine: ValuationCombine;
  onFiltersChange: (f: ValuationFilterItem[]) => void;
  onCombineChange: (c: ValuationCombine) => void;
}

export function ValuationFilterSection({ filters, combine, onFiltersChange, onCombineChange }: ValuationFilterSectionProps) {
  const add = () => {
    onFiltersChange([...filters, getDefaultValuationFilter()]);
  };

  const update = (index: number, f: ValuationFilterItem) => {
    const next = [...filters];
    next[index] = f;
    onFiltersChange(next);
  };

  const remove = (index: number) => {
    onFiltersChange(filters.filter((_, i) => i !== index));
  };

  return (
    <div>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 8 }}>
        <label style={{ fontSize: '0.9rem' }}>
          기업가치 조건
          {filters.length > 0 && (
            <span style={{ marginLeft: 8 }}>
              <select
                value={combine}
                onChange={(e) => onCombineChange(e.target.value as ValuationCombine)}
                style={{ padding: '2px 8px', borderRadius: 4, fontSize: '0.8rem' }}
                title="조건 결합"
              >
                <option value="AND">AND</option>
                <option value="OR">OR</option>
              </select>
            </span>
          )}
        </label>
        <button type="button" onClick={add} style={{ padding: '4px 12px', fontSize: '0.85rem' }}>+ 조건 추가</button>
      </div>
      {filters.length === 0 && (
        <div style={{ padding: '1rem', background: 'var(--surface-hover)', borderRadius: 8, color: 'var(--text-muted)', fontSize: '0.9rem' }}>
          조건을 추가하면 유니버스 종목에 기업가치 필터가 적용됩니다.
        </div>
      )}
      {filters.map((f, i) => (
        <ValuationFilterCard
          key={f.id}
          filter={f}
          onChange={(updated) => update(i, updated)}
          onRemove={() => remove(i)}
        />
      ))}
    </div>
  );
}
