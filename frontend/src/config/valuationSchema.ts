/** 기업가치 지표 50개 */
export const VALUATION_METRICS = [
  { id: 'PER', label: 'PER' },
  { id: 'Forward PER', label: 'Forward PER' },
  { id: 'PBR', label: 'PBR' },
  { id: 'PSR', label: 'PSR' },
  { id: 'PEG', label: 'PEG' },
  { id: 'PCR', label: 'PCR' },
  { id: 'EV/EBITDA', label: 'EV/EBITDA' },
  { id: 'EV/Sales', label: 'EV/Sales' },
  { id: 'Dividend Yield', label: 'Dividend Yield' },
  { id: 'ROE', label: 'ROE' },
  { id: 'ROA', label: 'ROA' },
  { id: 'ROIC', label: 'ROIC' },
  { id: 'Gross Margin', label: 'Gross Margin' },
  { id: 'Operating Margin', label: 'Operating Margin' },
  { id: 'Net Margin', label: 'Net Margin' },
  { id: 'EBITDA Margin', label: 'EBITDA Margin' },
  { id: 'Current Ratio', label: 'Current Ratio' },
  { id: 'Quick Ratio', label: 'Quick Ratio' },
  { id: 'Debt/Equity', label: 'Debt/Equity' },
  { id: 'Interest Coverage', label: 'Interest Coverage' },
  { id: 'Revenue Growth YoY', label: 'Revenue Growth YoY' },
  { id: 'Revenue CAGR 3Y', label: 'Revenue CAGR 3Y' },
  { id: 'EPS Growth YoY', label: 'EPS Growth YoY' },
  { id: 'EPS CAGR 3Y', label: 'EPS CAGR 3Y' },
  { id: 'Net Income Growth YoY', label: 'Net Income Growth YoY' },
  { id: 'Operating Income Growth YoY', label: 'Operating Income Growth YoY' },
  { id: 'FCF Growth YoY', label: 'FCF Growth YoY' },
  { id: 'FCF Yield', label: 'FCF Yield' },
  { id: 'Market Cap', label: 'Market Cap' },
  { id: 'Enterprise Value', label: 'Enterprise Value' },
  { id: 'Beta', label: 'Beta' },
  { id: 'Price to Free Cash Flow', label: 'Price to Free Cash Flow' },
  { id: 'Book Value Growth YoY', label: 'Book Value Growth YoY' },
  { id: 'Asset Growth YoY', label: 'Asset Growth YoY' },
  { id: 'Liability Growth YoY', label: 'Liability Growth YoY' },
  { id: 'Shares Outstanding', label: 'Shares Outstanding' },
  { id: 'Share Dilution YoY', label: 'Share Dilution YoY' },
  { id: 'Price 52W High Gap', label: 'Price 52W High Gap' },
  { id: 'Price 52W Low Gap', label: 'Price 52W Low Gap' },
  { id: 'Insider Ownership', label: 'Insider Ownership' },
  { id: 'Institutional Ownership', label: 'Institutional Ownership' },
  { id: 'Short Interest', label: 'Short Interest' },
  { id: 'Short Float', label: 'Short Float' },
  { id: 'Payout Ratio', label: 'Payout Ratio' },
  { id: 'Altman Z Score', label: 'Altman Z Score' },
  { id: 'Piotroski F Score', label: 'Piotroski F Score' },
  { id: 'Return on Invested Capital Growth', label: 'Return on Invested Capital Growth' },
  { id: 'Gross Profit Growth YoY', label: 'Gross Profit Growth YoY' },
  { id: 'Operating Cash Flow Growth YoY', label: 'Operating Cash Flow Growth YoY' },
  { id: 'Net Debt / EBITDA', label: 'Net Debt / EBITDA' },
] as const;

export const VALUATION_OPERATORS = [
  { value: '>', label: '>' },
  { value: '>=', label: '>=' },
  { value: '<', label: '<' },
  { value: '<=', label: '<=' },
  { value: 'between', label: 'between' },
  { value: 'topN', label: 'topN' },
  { value: 'bottomN', label: 'bottomN' },
] as const;

export const SORT_DIRECTIONS = [
  { value: 'asc', label: '오름차순' },
  { value: 'desc', label: '내림차순' },
] as const;

export const NULL_HANDLINGS = [
  { value: 'exclude', label: '제외' },
  { value: 'include', label: '포함' },
  { value: 'worst', label: '최악' },
  { value: 'best', label: '최선' },
] as const;

import type { ValuationCondition, ValuationStrategyGroup } from '../types';

export function getDefaultValuationFilter(): import('../types').ValuationFilterItem {
  return getDefaultValuationCondition();
}

export function getDefaultValuationCondition(): ValuationCondition {
  return {
    id: crypto.randomUUID?.() ?? `vc-${Date.now()}`,
    metric: 'PER',
    operator: '<=',
    value: 20,
    minValue: undefined,
    maxValue: undefined,
    rankN: undefined,
    weight: undefined,
    sortDirection: 'asc',
    nullHandling: 'exclude',
    enabled: true,
  };
}

const DEFAULT_GROUP_NAME = '기본 기업가치 전략';
const DEFAULT_GROUP_ID = 'default-valuation-group';

export function getDefaultValuationStrategyGroup(): ValuationStrategyGroup {
  return {
    id: `${DEFAULT_GROUP_ID}-${Date.now()}`,
    name: DEFAULT_GROUP_NAME,
    enabled: true,
    conditions: [getDefaultValuationCondition()],
  };
}

export function migrateValuationFiltersToStrategyGroups(
  filters: import('../types').ValuationFilterItem[] | undefined,
  _combine: import('../types').ValuationCombine | undefined
): ValuationStrategyGroup[] {
  if (!filters || filters.length === 0) return [];
  return [
    {
      id: DEFAULT_GROUP_ID,
      name: DEFAULT_GROUP_NAME,
      enabled: true,
      conditions: filters.map((f) => ({ ...f, id: f.id || (crypto.randomUUID?.() ?? `vc-${Date.now()}-${Math.random()}`) })),
    },
  ];
}
