import type { UniverseDto } from '../types';

export type UniverseSummary = {
  label: string;
  count: number;
  text: string;
};

function safeArrayLength(v: unknown): number {
  return Array.isArray(v) ? v.length : 0;
}

function detectIndustryMultiBlock(universe: UniverseDto): boolean {
  const v = universe.virtualEtf;
  const dn = (v?.displayName ?? '').toUpperCase();
  const st = (v?.sourceType ?? '').toString().toUpperCase();

  // heuristic: 레거시/가상ETF 기반에서 "multi" 구성을 암시하는 값들
  return (
    dn.includes('MULTI') ||
    dn.includes('SECTOR_MULTI') ||
    st.includes('MULTI') ||
    st.includes('SECTOR_MULTI_MIXED') ||
    st.includes('INDUSTRY_MULTI')
  );
}

export function summarizeUniverse(universe?: UniverseDto | null): UniverseSummary {
  const mode = universe?.mode;

  if (!universe || !mode) {
    return { label: '유니버스', count: 0, text: '-' };
  }

  if (mode === 'SYMBOLS') {
    const count = safeArrayLength(universe.symbols);
    return { label: '유니버스', count, text: `종목 ${count}개` };
  }

  if (mode === 'SECTORS' || mode === 'SECTOR') {
    const sectorsCount = safeArrayLength(universe.sectors);
    const count = sectorsCount > 0 ? sectorsCount : universe.selectedSector ? 1 : 0;
    return { label: '유니버스', count, text: `섹터 ${count}개` };
  }

  if (mode === 'INDUSTRIES') {
    const blocks = safeArrayLength(universe.sectorIndustrySelections);
    if (blocks > 0) {
      return { label: '유니버스', count: blocks, text: `산업/섹터 블록 ${blocks}개` };
    }

    if (universe.selectedSector) {
      return { label: '유니버스', count: 1, text: '산업/섹터 블록 1개' };
    }

    const v = universe.virtualEtf;
    const constituentCount = typeof v?.constituentCount === 'number' ? v.constituentCount : 0;
    const constituentsLen = safeArrayLength(v?.constituents);
    const hasConstituents = !!v?.enabled && (constituentCount > 0 || constituentsLen > 0);

    if (!hasConstituents) {
      return { label: '유니버스', count: 0, text: '산업/섹터 블록 0개' };
    }

    // 레거시 저장 케이스: 블록 수를 알 수 없더라도 0은 피한다.
    const multi = detectIndustryMultiBlock(universe);
    const count = multi ? 2 : 1;
    return { label: '유니버스', count, text: `산업/섹터 블록 ${count}개` };
  }

  return { label: '유니버스', count: 0, text: '-' };
}

