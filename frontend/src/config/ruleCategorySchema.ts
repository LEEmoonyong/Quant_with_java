import type { IndicatorOption } from './indicatorSchema';

/**
 * Rules 단계에서 카테고리별 지표 선택용.
 * indicatorSchema의 category와 매핑.
 */
export const RULE_CATEGORIES: { id: string; label: string }[] = [
  { id: 'Trend', label: '추세지표' },
  { id: 'Momentum', label: '모멘텀 지표' },
  { id: 'MeanReversion', label: '평균회귀 지표' },
  { id: 'Volatility', label: '변동성 지표' },
  { id: 'Breakout', label: '가격 액션 패턴' },
  { id: 'Volume', label: '거래량 지표' },
  { id: 'ChartPattern', label: '차트 패턴' },
  { id: 'Valuation', label: '기업가치' },
  { id: 'Fixed', label: '고정 (손절/익절)' },
  { id: 'ATR', label: 'ATR' },
  { id: 'Indicator', label: '지표' },
  { id: 'Time', label: '시간' },
  // TA-Lib 호환 지표. 파이썬(TA-Lib)으로 그대로 옮겨 적을 수 있는 것들이다.
  { id: 'TALIB_OVERLAP', label: 'TA-Lib 이동평균·밴드' },
  { id: 'TALIB_MOMENTUM', label: 'TA-Lib 모멘텀' },
  { id: 'TALIB_VOLATILITY', label: 'TA-Lib 변동성' },
  { id: 'TALIB_VOLUME', label: 'TA-Lib 거래량' },
  { id: 'TALIB_PATTERN', label: 'TA-Lib 캔들패턴' },
  { id: 'TALIB_STAT', label: 'TA-Lib 통계' },
  { id: 'TALIB_CYCLE', label: 'TA-Lib 사이클' },
  { id: 'TALIB_PRICE', label: 'TA-Lib 가격변환' },
  { id: 'TALIB_MATH', label: 'TA-Lib 수학 함수' },
];

/** Entry 지표에서 실제 사용 중인 카테고리만 추출 (순서 유지) */
export function getEntryCategories(indicators: IndicatorOption[]): { id: string; label: string }[] {
  const seen = new Set<string>();
  const out: { id: string; label: string }[] = [];
  for (const i of indicators) {
    const cat = i.category ?? 'Indicator';
    if (!seen.has(cat)) {
      seen.add(cat);
      out.push(RULE_CATEGORIES.find((c) => c.id === cat) ?? { id: cat, label: cat });
    }
  }
  return out;
}

/** Exit 지표에서 실제 사용 중인 카테고리만 추출 */
export function getExitCategories(indicators: IndicatorOption[]): { id: string; label: string }[] {
  return getEntryCategories(indicators);
}

/** 카테고리로 지표 필터 (전체 선택 시 필터 없음) */
export function filterIndicatorsByCategory(
  indicators: IndicatorOption[],
  categoryId: string | null
): IndicatorOption[] {
  if (!categoryId || categoryId === '') return indicators;
  return indicators.filter((i) => (i.category ?? 'Indicator') === categoryId);
}
