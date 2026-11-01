import type { UniverseDto, RuleGroupDto, ValuationStrategyGroup } from '../../types';
import { summarizeUniverse } from '../../utils/universeSummary';

interface WizardStepReviewProps {
  name: string;
  description: string;
  universe: UniverseDto;
  valuationStrategyGroups: ValuationStrategyGroup[];
  entryRuleGroups: RuleGroupDto[];
  exitRuleGroups: RuleGroupDto[];
  stopLossPercent: number;
  takeProfitPercent: number;
  trailingStopPercent: number;
}

export function WizardStepReview({
  name,
  description,
  universe,
  valuationStrategyGroups,
  entryRuleGroups,
  exitRuleGroups,
  stopLossPercent,
  takeProfitPercent,
  trailingStopPercent,
}: WizardStepReviewProps) {
  const universeSummary = summarizeUniverse(universe);

  return (
    <div>
      <h3 style={{ marginTop: 0, marginBottom: '0.75rem', fontSize: '1rem' }}>최종 검토</h3>
      <p style={{ fontSize: '0.9rem', color: 'var(--text-muted)', marginBottom: '1rem' }}>
        설정을 확인한 뒤 저장하세요.
      </p>
      <div style={{ display: 'flex', flexDirection: 'column', gap: '1rem' }}>
        <div style={{ padding: '1rem', background: 'var(--surface-hover)', borderRadius: 8 }}>
          <strong>전략 이름</strong>: {name || '(미입력)'}
          {description && <div style={{ fontSize: '0.9rem', color: 'var(--text-muted)' }}>{description}</div>}
        </div>
        <div style={{ padding: '1rem', background: 'var(--surface-hover)', borderRadius: 8 }}>
          <strong>유니버스</strong>: {universeSummary.text}
        </div>
        {/* 기업가치는 Rules로 통합되었다. 통합 전에 저장한 전략에만 남아 있으므로 그때만 표시한다. */}
        {valuationStrategyGroups.length > 0 && (
          <div style={{ padding: '1rem', background: 'var(--surface-hover)', borderRadius: 8 }}>
            <strong>기업가치 전략 (이전 방식 · 종목 선별)</strong>: {valuationStrategyGroups.length}개 그룹
            {valuationStrategyGroups.map((g) => (
              <div key={g.id} style={{ marginLeft: 12, fontSize: '0.9rem' }}>
                - {g.name}: {g.conditions.length}개 조건 {!g.enabled && '(비활성)'}
              </div>
            ))}
            <div style={{ marginTop: 6, fontSize: '0.85rem', color: 'var(--text-muted)' }}>
              이제 기업가치는 Rules의 &apos;기업가치&apos; 카테고리에서 진입/청산 타이밍 조건으로 설정합니다.
            </div>
          </div>
        )}
        <div style={{ padding: '1rem', background: 'var(--surface-hover)', borderRadius: 8 }}>
          <strong>Entry 그룹</strong>: {entryRuleGroups.length}개 (그룹 간 OR)
          {entryRuleGroups.map((g) => (
            <div key={g.id} style={{ marginLeft: 12, fontSize: '0.9rem' }}>
              - {g.name}: {g.conditions.length}개 조건 {!g.enabled && '(비활성)'}
            </div>
          ))}
        </div>
        <div style={{ padding: '1rem', background: 'var(--surface-hover)', borderRadius: 8 }}>
          <strong>Exit 그룹</strong>: {exitRuleGroups.length}개 (그룹 간 OR)
          {exitRuleGroups.map((g) => (
            <div key={g.id} style={{ marginLeft: 12, fontSize: '0.9rem' }}>
              - {g.name}: {g.conditions.length}개 조건 {!g.enabled && '(비활성)'}
            </div>
          ))}
        </div>
        <div style={{ padding: '1rem', background: 'var(--surface-hover)', borderRadius: 8 }}>
          <strong>리스크</strong>: 손절 {stopLossPercent}% / 익절 {takeProfitPercent}% / 트레일링스탑 {trailingStopPercent}%
        </div>
      </div>
    </div>
  );
}
