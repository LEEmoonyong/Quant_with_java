import { ValuationConditionEditor, conditionSummaryText } from './ValuationConditionEditor';
import { getDefaultValuationCondition } from '../../config/valuationSchema';
import type { ValuationStrategyGroup, ValuationCondition } from '../../types';

interface ValuationStrategyGroupEditorProps {
  group: ValuationStrategyGroup;
  onChange: (g: ValuationStrategyGroup) => void;
  onRemove: () => void;
  showOrBadge?: boolean;
}

export function ValuationStrategyGroupEditor({
  group,
  onChange,
  onRemove,
  showOrBadge = false,
}: ValuationStrategyGroupEditorProps) {
  const enabledConditions = group.conditions.filter((c) => c.enabled);
  const summary =
    enabledConditions.length === 0
      ? '(조건 없음)'
      : enabledConditions.map((c) => conditionSummaryText(c)).join(' AND ');

  const update = (patch: Partial<ValuationStrategyGroup>) => {
    onChange({ ...group, ...patch });
  };

  const addCondition = () => {
    update({ conditions: [...group.conditions, getDefaultValuationCondition()] });
  };

  const updateCondition = (index: number, c: ValuationCondition) => {
    const next = [...group.conditions];
    next[index] = c;
    update({ conditions: next });
  };

  const removeCondition = (index: number) => {
    update({ conditions: group.conditions.filter((_, i) => i !== index) });
  };

  return (
    <div
      style={{
        border: '1px solid var(--border)',
        borderRadius: 12,
        overflow: 'hidden',
        marginBottom: showOrBadge ? 0 : 12,
      }}
    >
      {showOrBadge && (
        <div
          style={{
            padding: '4px 12px',
            background: 'var(--accent-muted)',
            color: 'var(--accent)',
            fontSize: '0.75rem',
            fontWeight: 600,
            textAlign: 'center',
          }}
        >
          OR
        </div>
      )}
      <div style={{ padding: '1rem', background: 'var(--surface)' }}>
        <div style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: 8, marginBottom: 12 }}>
          <input
            type="text"
            value={group.name}
            onChange={(e) => update({ name: e.target.value.trim() || group.name })}
            placeholder="그룹 이름"
            style={{ flex: '1 1 200px', minWidth: 160, padding: '6px 10px', fontSize: '0.95rem' }}
          />
          <label style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
            <input
              type="checkbox"
              checked={group.enabled}
              onChange={(e) => update({ enabled: e.target.checked })}
            />
            <span style={{ fontSize: '0.85rem' }}>활성</span>
          </label>
          <button
            type="button"
            onClick={onRemove}
            style={{ padding: '4px 10px', fontSize: '0.8rem', marginLeft: 'auto' }}
          >
            그룹 삭제
          </button>
        </div>
        <div
          style={{
            fontSize: '0.8rem',
            color: 'var(--text-muted)',
            marginBottom: 10,
            padding: '6px 10px',
            background: 'var(--surface-hover)',
            borderRadius: 6,
          }}
        >
          <strong>요약</strong> (그룹 내 모든 조건 만족 시 이 그룹 통과): {summary}
        </div>
        <div style={{ marginBottom: 8 }}>
          {group.conditions.map((c, i) => (
            <ValuationConditionEditor
              key={c.id}
              condition={c}
              onChange={(updated) => updateCondition(i, updated)}
              onRemove={() => removeCondition(i)}
            />
          ))}
        </div>
        <button
          type="button"
          onClick={addCondition}
          style={{ padding: '6px 12px', fontSize: '0.85rem', marginTop: 4 }}
        >
          + 조건 추가
        </button>
      </div>
    </div>
  );
}
