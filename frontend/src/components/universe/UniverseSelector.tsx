import { SymbolMultiSelect } from './SymbolMultiSelect';
import { SectorSelectionBuilder } from './SectorSelectionBuilder';
import type {
  UniverseDto,
  UniverseMode,
  MarketCapGroup,
  SectorIndustrySelectionDto,
} from '../../types';

interface UniverseSelectorProps {
  value: UniverseDto;
  onChange: (u: UniverseDto) => void;
}

export function UniverseSelector({ value, onChange }: UniverseSelectorProps) {
  const mode: UniverseMode = (!value.mode || !((['SYMBOLS','SECTOR','SECTORS','INDUSTRIES'] as const).includes(value.mode as UniverseMode)))
    ? 'SYMBOLS'
    : (value.mode as UniverseMode);
  const symbols = value.symbols ?? [];
  const sectorIndustrySelections = value.sectorIndustrySelections ?? [];
  // Virtual ETF 미리보기 제거(요구사항)
  // - 수정 전: 선택 변경 시 preview API 호출 + 로딩/에러/데이터 state 관리 + VirtualEtfPreviewCard 렌더링
  // - 수정 후: 미리보기 영역/상태/API 호출을 완전히 제거하고, 섹터/산업 선택 UI만 유지

  const setMode = (m: UniverseMode) => {
    const next = m === 'SECTOR' ? 'SECTORS' : m;
    const nextValue: UniverseDto = {
      mode: next,
      symbols: next === 'SYMBOLS' ? value.symbols : [],
      sectors: next === 'SECTORS' ? value.sectors : [],
    };
    if (next === 'INDUSTRIES') {
      // 기존 legacy 필드 또는 sectors 배열을 sectorIndustrySelections 로 초기화
      const legacySelections: SectorIndustrySelectionDto[] = (() => {
        if (value.sectorIndustrySelections && value.sectorIndustrySelections.length > 0) {
          return value.sectorIndustrySelections;
        }
        if (value.selectedSector) {
          const effIndustry = value.selectedIndustry && value.selectedIndustry !== '' ? value.selectedIndustry : 'ANY';
          const industries = [effIndustry];
          const capGroup =
            effIndustry === 'ANY' && value.marketCapGroup ? (value.marketCapGroup as MarketCapGroup) : null;
          return [
            {
              sector: value.selectedSector,
              industries,
              capGroup,
            },
          ];
        }
        if (value.sectors && value.sectors.length > 0) {
          return value.sectors.map((s) => ({
            sector: s,
            industries: ['ANY'],
            capGroup: null,
          }));
        }
        return [];
      })();
      nextValue.sectorIndustrySelections = legacySelections;
      // 수정 전: INDUSTRIES 모드 진입 시 virtual ETF를 사용하도록 플래그를 켰음(미리보기 의존)
      // 수정 후: 미리보기 제거 요구사항에 맞춰 virtual ETF 자동 활성화는 하지 않음
      nextValue.useVirtualEtf = false;
      nextValue.virtualEtf = undefined;
    }
    onChange(nextValue);
  };

  const setSymbols = (s: string[]) => {
    onChange({ ...value, symbols: s });
  };

  const setSectorIndustrySelections = (next: SectorIndustrySelectionDto[]) => {
    // 하위호환을 위해, 단일 블록 + ANY 인 경우에는 legacy 필드도 함께 세팅
    let selectedSectorLegacy: string | undefined;
    let selectedIndustryLegacy: string | undefined;
    let marketCapGroupLegacy: MarketCapGroup | undefined;

    if (next.length === 1) {
      const block = next[0];
      const industries = block.industries ?? [];
      if (industries.length === 1) {
        selectedSectorLegacy = block.sector;
        selectedIndustryLegacy = industries[0];
        if (industries[0] === 'ANY' && block.capGroup) {
          marketCapGroupLegacy = block.capGroup as MarketCapGroup;
        }
      }
    }

    onChange({
      ...value,
      sectorIndustrySelections: next,
      selectedSector: selectedSectorLegacy,
      selectedIndustry: selectedIndustryLegacy,
      marketCapGroup: marketCapGroupLegacy,
      // 새로운 구조를 쓰기 시작하면 기존 sectors/industries 는 의미가 없으므로 그대로 두되,
      // resolver 에서는 sectorIndustrySelections 우선 사용(Phase3~) 예정.
    });
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '1rem' }}>
      <div>
        <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 6 }}>유니버스 모드</label>
        <div style={{ display: 'flex', gap: 12, flexWrap: 'wrap' }}>
          {(['SYMBOLS', 'INDUSTRIES'] as const).map((m) => (
            <label key={m} style={{ display: 'flex', alignItems: 'center', gap: 6, cursor: 'pointer' }}>
              <input
                type="radio"
                name="universe-mode"
                checked={mode === m}
                onChange={() => setMode(m)}
              />
              <span>{m === 'SYMBOLS' ? '종목 선택' : '섹터 선택'}</span>
            </label>
          ))}
        </div>
      </div>

      {mode === 'SYMBOLS' && (
        <div>
          <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 6 }}>종목 (멀티 선택)</label>
          <SymbolMultiSelect value={symbols} onChange={setSymbols} placeholder="티커 또는 종목명 검색" />
        </div>
      )}

      {mode === 'INDUSTRIES' && (
        <>
          <SectorSelectionBuilder value={sectorIndustrySelections} onChange={setSectorIndustrySelections} />
        </>
      )}
    </div>
  );
}
