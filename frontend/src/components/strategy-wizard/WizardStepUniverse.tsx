import { useEffect } from 'react';
import { UniverseSelector } from '../universe/UniverseSelector';
import type { UniverseDto } from '../../types';

interface WizardStepUniverseProps {
  value: UniverseDto;
  onChange: (u: UniverseDto) => void;
  onValidate: (valid: boolean) => void;
}

export function WizardStepUniverse({ value, onChange, onValidate }: WizardStepUniverseProps) {
  const mode = !value.mode || !((['SYMBOLS','SECTOR','SECTORS','INDUSTRIES'] as const).includes(value.mode as 'SYMBOLS'|'SECTOR'|'SECTORS'|'INDUSTRIES')) ? 'SYMBOLS' : value.mode;
  const sectorIndustrySelections = value.sectorIndustrySelections ?? [];

  const hasValidSectorIndustrySelections =
    sectorIndustrySelections.length > 0 &&
    sectorIndustrySelections.every((sel) => {
      if (!sel.sector) return false;
      const industries = sel.industries ?? [];
      if (industries.length === 0) return false;
      // (변경) ANY(섹터 전체) + 구체 industry 동시 선택을 허용한다.
      // 수정 전: hasAny && hasSpecific 인 경우 invalid 처리하여 "섹터 전체 + 특정 산업 추가"를 막았음
      // 수정 후: 선택이 1개 이상이면 유효 (세부 정책은 resolver/backend에서 처리)
      return true;
    });

  // Virtual ETF 미리보기 제거(요구사항)로 인해, 프론트 검증에서 preview 결과(virtualEtf.constituents)에 의존하지 않는다.
  // 레거시 저장값 호환을 위해 selectedSector/selectedIndustry 기반의 최소 검증만 유지한다.
  const legacyIndustriesValid = !!value.selectedSector && !!value.selectedIndustry;

  const valid =
    (mode === 'SYMBOLS' && (value.symbols?.length ?? 0) > 0) ||
    ((mode === 'SECTORS' || mode === 'SECTOR') && (value.sectors?.length ?? 0) > 0) ||
    (mode === 'INDUSTRIES' && (hasValidSectorIndustrySelections || legacyIndustriesValid));
  useEffect(() => {
    onValidate(valid);
  }, [valid, onValidate]);

  return (
    <div>
      <h3 style={{ marginTop: 0, marginBottom: '0.75rem', fontSize: '1rem' }}>유니버스 설정</h3>
      <p style={{ fontSize: '0.9rem', color: 'var(--text-muted)', marginBottom: '1rem' }}>
        전략이 적용될 종목 범위를 선택하세요. 종목 선택 또는 섹터 선택 중 하나를 고릅니다.
      </p>
      <UniverseSelector value={value} onChange={onChange} />
      {!valid && (mode === 'SYMBOLS' || mode === 'SECTORS' || mode === 'SECTOR') && (
        <p style={{ marginTop: '0.5rem', fontSize: '0.85rem', color: 'var(--error)' }}>
          {mode === 'SYMBOLS' ? '종목을 1개 이상 선택하세요.' : '섹터를 1개 이상 선택하세요.'}
        </p>
      )}
      {!valid && mode === 'INDUSTRIES' && (
        <p style={{ marginTop: '0.5rem', fontSize: '0.85rem', color: 'var(--error)' }}>
          섹터를 1개 이상 선택하고, 각 섹터마다 industry 또는 ANY를 선택하세요.
        </p>
      )}
    </div>
  );
}
