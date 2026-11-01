import { ValuationStrategySection } from '../valuation/ValuationStrategySection';
import type { ValuationStrategyGroup } from '../../types';

interface WizardStepValuationProps {
  valuationStrategyGroups: ValuationStrategyGroup[];
  onValuationStrategyGroupsChange: (groups: ValuationStrategyGroup[]) => void;
}

export function WizardStepValuation({
  valuationStrategyGroups,
  onValuationStrategyGroupsChange,
}: WizardStepValuationProps) {
  return (
    <div>
      <h3 style={{ marginTop: 0, marginBottom: '0.75rem', fontSize: '1rem' }}>기업가치 전략</h3>
      <p style={{ fontSize: '0.9rem', color: 'var(--text-muted)', marginBottom: '1rem' }}>
        여러 기업가치 전략 그룹을 만들 수 있습니다. 그룹 내부 조건은 모두 만족(AND), 그룹들 사이는 하나라도 만족(OR)하면 통과합니다.
      </p>
      <ValuationStrategySection
        groups={valuationStrategyGroups}
        onGroupsChange={onValuationStrategyGroupsChange}
      />
    </div>
  );
}
