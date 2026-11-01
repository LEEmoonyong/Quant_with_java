import { ValuationStrategyGroupEditor } from './ValuationStrategyGroupEditor';
import { getDefaultValuationStrategyGroup } from '../../config/valuationSchema';
import type { ValuationStrategyGroup } from '../../types';

interface ValuationStrategySectionProps {
  groups: ValuationStrategyGroup[];
  onGroupsChange: (groups: ValuationStrategyGroup[]) => void;
}

export function ValuationStrategySection({ groups, onGroupsChange }: ValuationStrategySectionProps) {
  const addGroup = () => {
    onGroupsChange([...groups, getDefaultValuationStrategyGroup()]);
  };

  const updateGroup = (index: number, g: ValuationStrategyGroup) => {
    const next = [...groups];
    next[index] = g;
    onGroupsChange(next);
  };

  const removeGroup = (index: number) => {
    onGroupsChange(groups.filter((_, i) => i !== index));
  };

  return (
    <div>
      <p style={{ fontSize: '0.9rem', color: 'var(--text-muted)', marginBottom: 12 }}>
        기업가치 전략 그룹 내부 조건은 <strong>모두 만족(AND)</strong>해야 하고, 여러 그룹 중{' '}
        <strong>하나라도 만족(OR)</strong>하면 통과합니다. 예: 가치 전략 A 또는 가치 전략 B
      </p>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 12 }}>
        <span style={{ fontSize: '0.9rem' }}>기업가치 전략 그룹</span>
        <button type="button" onClick={addGroup} style={{ padding: '6px 14px', fontSize: '0.9rem' }}>
          기업가치 전략 추가
        </button>
      </div>
      {groups.length === 0 && (
        <div
          style={{
            padding: '1.5rem',
            background: 'var(--surface-hover)',
            borderRadius: 8,
            color: 'var(--text-muted)',
            fontSize: '0.9rem',
          }}
        >
          그룹을 추가하면 유니버스 종목에 기업가치 전략이 적용됩니다. 비어 있어도 저장 가능합니다.
        </div>
      )}
      {groups.map((g, i) => (
        <ValuationStrategyGroupEditor
          key={g.id}
          group={g}
          onChange={(updated) => updateGroup(i, updated)}
          onRemove={() => removeGroup(i)}
          showOrBadge={i > 0}
        />
      ))}
    </div>
  );
}
