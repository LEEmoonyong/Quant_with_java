/**
 * 모델 빌더에서 사용하는 정적 프리셋 카탈로그.
 * yieldPct / annualRatePct는 표시용 + 백테스트에서 fallback으로 사용.
 */

export interface BondPreset {
  symbol: string;     // 데이터 로드용 (Yahoo Finance ETF 티커)
  name: string;       // 표시명
  yieldPct: number;   // 현재 SEC yield / 30일 yield (표시용)
  duration?: string;  // 듀레이션/만기 영역
}

/** 대표 채권 ETF 프리셋 (yield는 2024년 말 기준 근사치) */
export const BOND_PRESETS: BondPreset[] = [
  { symbol: 'BIL',  name: '1-3개월 美국채 (BIL)',          yieldPct: 5.30, duration: '단기' },
  { symbol: 'SHY',  name: '1-3년 美국채 (SHY)',            yieldPct: 4.70, duration: '단기' },
  { symbol: 'IEF',  name: '7-10년 美국채 (IEF)',           yieldPct: 4.20, duration: '중기' },
  { symbol: 'TLT',  name: '20+년 美국채 (TLT)',            yieldPct: 4.50, duration: '장기' },
  { symbol: 'AGG',  name: '미국 종합 채권 (AGG)',          yieldPct: 4.00, duration: '종합' },
  { symbol: 'BND',  name: 'Vanguard 종합 채권 (BND)',      yieldPct: 4.10, duration: '종합' },
  { symbol: 'LQD',  name: '투자등급 회사채 (LQD)',         yieldPct: 5.00, duration: '중장기' },
  { symbol: 'HYG',  name: '하이일드 회사채 (HYG)',         yieldPct: 7.50, duration: '중기' },
  { symbol: 'TIP',  name: '美 물가연동채 (TIP)',           yieldPct: 4.50, duration: '중장기' },
  { symbol: 'MUB',  name: '美 지방채 (MUB)',               yieldPct: 3.50, duration: '중장기' },
  { symbol: 'EMB',  name: '신흥국 국채 USD (EMB)',         yieldPct: 6.50, duration: '중장기' },
  { symbol: 'PFF',  name: '美 우선주 (PFF)',               yieldPct: 6.30, duration: '장기' },
];

export type CurrencyCode = 'KRW' | 'USD' | 'JPY' | 'CNY' | 'EUR' | 'GBP';

export interface CurrencyPreset {
  code: CurrencyCode;
  name: string;
  /** 해당 통화 단기 기준금리 (연 %) */
  annualRatePct: number;
  /** KRW 환산용 Yahoo Finance 환율 심볼 (1 단위 통화 → KRW). 원화는 null */
  fxSymbolToKrw: string | null;
}

export const CURRENCY_PRESETS: CurrencyPreset[] = [
  { code: 'KRW', name: '원화 (KRW)',  annualRatePct: 3.50, fxSymbolToKrw: null },
  { code: 'USD', name: '달러 (USD)',  annualRatePct: 5.30, fxSymbolToKrw: 'KRW=X' },
  { code: 'JPY', name: '엔화 (JPY)',  annualRatePct: 0.25, fxSymbolToKrw: 'JPYKRW=X' },
  { code: 'CNY', name: '위안화 (CNY)', annualRatePct: 3.45, fxSymbolToKrw: 'CNYKRW=X' },
  { code: 'EUR', name: '유로 (EUR)',  annualRatePct: 4.00, fxSymbolToKrw: 'EURKRW=X' },
  { code: 'GBP', name: '파운드 (GBP)', annualRatePct: 5.25, fxSymbolToKrw: 'GBPKRW=X' },
];

export type AlternativeKind = 'GOLD' | 'SILVER' | 'REAL_ESTATE' | 'COMMODITY_ETF';

export interface AlternativePreset {
  kind: AlternativeKind;
  symbol?: string;
  name: string;
  description?: string;
  /** REAL_ESTATE 등 시장데이터 없을 때 적용할 기본 연수익률 */
  defaultAnnualReturnPct?: number;
  /** true면 사용자가 customAnnualReturnPct를 직접 설정 */
  userDefinedReturn?: boolean;
}

export const ALTERNATIVE_PRESETS: AlternativePreset[] = [
  { kind: 'GOLD',          symbol: 'GLD', name: '금 (GLD)',         description: '실제 시장 데이터' },
  { kind: 'SILVER',        symbol: 'SLV', name: '은 (SLV)',         description: '실제 시장 데이터' },
  { kind: 'COMMODITY_ETF', symbol: 'DBC', name: '원자재 ETF (DBC)', description: '실제 시장 데이터' },
  { kind: 'COMMODITY_ETF', symbol: 'USO', name: '원유 (USO)',       description: '실제 시장 데이터' },
  { kind: 'REAL_ESTATE',                  name: '부동산 (수동 수익률)', description: '시장데이터 없음', defaultAnnualReturnPct: 2.5, userDefinedReturn: true },
];
