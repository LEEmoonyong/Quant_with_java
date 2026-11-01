import type { SectorIndustrySelectionDto } from '../../types';
import { IndustryMultiSelect } from './IndustryMultiSelect';
import { MarketCapGroupSelector } from './MarketCapGroupSelector';

interface SectorIndustrySelectionCardProps {
  selection: SectorIndustrySelectionDto;
  onChange: (next: SectorIndustrySelectionDto) => void;
  onRemove: () => void;
}

/**
 * 단일 섹터에 대한 industry/ANY/capGroup 선택 카드.
 */
export function SectorIndustrySelectionCard({ selection, onChange, onRemove }: SectorIndustrySelectionCardProps) {
  const industries = selection.industries ?? [];
  const hasAnyOnly = industries.length === 1 && industries[0] === 'ANY';
  const hasSpecific = industries.some((i) => i !== 'ANY');
  const isLegacySector = ![
    'Technology',
    'Communication Services',
    'Consumer Cyclical',
    'Consumer Defensive',
    'Financial Services',
    'Healthcare',
    'Industrials',
    'Energy',
    'Basic Materials',
    'Real Estate',
    'Utilities',
  ].includes(selection.sector);

  const handleIndustriesChange = (next: string[]) => {
    // 수정 전: ANY와 구체 industry가 같이 들어오면 ['ANY']로 강제하여 "섹터 전체 + 특정 산업" 동시 선택이 불가능했음
    // 수정 후: next를 그대로 유지(ANY와 구체 industry 동시 선택 허용)
    const cleaned = next;
    const nextSelection: SectorIndustrySelectionDto = {
      ...selection,
      industries: cleaned,
      // 구체 industry가 있으면 capGroup 은 null 처리
      capGroup: cleaned.length === 1 && cleaned[0] === 'ANY' ? selection.capGroup ?? null : null,
    };
    onChange(nextSelection);
  };

  const handleCapGroupChange = (cap: SectorIndustrySelectionDto['capGroup']) => {
    const nextSelection: SectorIndustrySelectionDto = {
      ...selection,
      capGroup: cap,
    };
    onChange(nextSelection);
  };

  return (
    <div
      style={{
        borderRadius: 12,
        border: '1px solid var(--border, #ddd)',
        padding: 12,
        display: 'flex',
        flexDirection: 'column',
        gap: 8,
        background: 'var(--surface, #111827)',
      }}
    >
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8 }}>
        <div>
          <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>섹터</div>
          <div style={{ fontSize: '0.95rem', fontWeight: 600 }}>{selection.sector}</div>
          {isLegacySector && (
            <div style={{ marginTop: 4, fontSize: '0.8rem', color: 'var(--warning, #856404)' }}>
              더 이상 지원되지 않는 legacy sector 입니다. 새 sector 체계로 다시 선택하거나 제거하세요.
            </div>
          )}
        </div>
        <button
          type="button"
          onClick={onRemove}
          style={{
            border: 'none',
            background: 'transparent',
            color: 'var(--text-muted)',
            cursor: 'pointer',
            fontSize: '0.8rem',
          }}
        >
          제거
        </button>
      </div>

      <IndustryMultiSelect
        sector={selection.sector}
        value={industries}
        onChange={handleIndustriesChange}
        disabled={isLegacySector}
      />

      <div>
        <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)', marginBottom: 4 }}>시가총액 그룹</div>
        <MarketCapGroupSelector
          value={hasAnyOnly ? (selection.capGroup as any) ?? null : null}
          onChange={(g) => handleCapGroupChange(g)}
          disabled={!hasAnyOnly || isLegacySector}
        />
        {hasSpecific && (
          <p style={{ marginTop: 4, fontSize: '0.75rem', color: 'var(--text-muted)' }}>
            구체 industry를 선택한 경우에는 시가총액 그룹을 사용할 수 없습니다.
          </p>
        )}
      </div>
    </div>
  );
}

