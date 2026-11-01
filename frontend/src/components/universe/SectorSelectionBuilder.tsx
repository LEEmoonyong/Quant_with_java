import type { SectorIndustrySelectionDto } from '../../types';
import { SectorMultiSelect } from './SectorMultiSelect';
import { SectorIndustrySelectionCard } from './SectorIndustrySelectionCard';

interface SectorSelectionBuilderProps {
  value: SectorIndustrySelectionDto[] | undefined;
  onChange: (next: SectorIndustrySelectionDto[]) => void;
}

/**
 * 섹터 멀티선택 + 섹터별 industry/ANY/capGroup 설정 빌더.
 * UniverseDto.sectorIndustrySelections 를 직접 편집한다.
 */
export function SectorSelectionBuilder({ value, onChange }: SectorSelectionBuilderProps) {
  const selections = value ?? [];
  const selectedSectors = selections.map((s) => s.sector);

  const handleSectorsChange = (sectors: string[]) => {
    // 제거된 섹터는 selection 에서 제거
    const nextSelections: SectorIndustrySelectionDto[] = [];
    for (const sector of sectors) {
      const existing = selections.find((s) => s.sector === sector);
      if (existing) {
        nextSelections.push(existing);
      } else {
        nextSelections.push({
          sector,
          industries: ['ANY'],
          capGroup: null,
        });
      }
    }
    onChange(nextSelections);
  };

  const handleSelectionChange = (idx: number, next: SectorIndustrySelectionDto) => {
    const copied = [...selections];
    copied[idx] = next;
    onChange(copied);
  };

  const handleRemove = (idx: number) => {
    const remaining = selections.filter((_, i) => i !== idx);
    onChange(remaining);
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
      <div>
        <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 6 }}>섹터 선택 (멀티)</label>
        <SectorMultiSelect value={selectedSectors} onChange={handleSectorsChange} />
        <p style={{ marginTop: 4, fontSize: '0.8rem', color: 'var(--text-muted)' }}>
          섹터를 여러 개 선택할 수 있습니다. 각 섹터마다 industry 또는 ANY를 별도로 선택합니다.
        </p>
      </div>

      {selections.length > 0 && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
          {selections.map((sel, idx) => (
            <SectorIndustrySelectionCard
              key={sel.sector}
              selection={sel}
              onChange={(next) => handleSelectionChange(idx, next)}
              onRemove={() => handleRemove(idx)}
            />
          ))}
        </div>
      )}
    </div>
  );
}

