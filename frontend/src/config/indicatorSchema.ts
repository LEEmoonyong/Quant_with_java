import { TALIB_INDICATORS } from './talibIndicators';

/** Strategy Builder 지표 스키마 */
export interface ParamSchema {
  key: string;
  label: string;
  default: number | string | boolean;
  step?: number;
  type?: 'number' | 'checkbox' | 'select';
  options?: { value: string; label: string }[];
}

export interface IndicatorOption {
  id: string;
  label: string;
  params: ParamSchema[];
  conditions: { value: string; label: string }[];
  category?: string;
  /** 조건 뒤에 임계값 입력칸을 표시할지 (예: PER <= 30 의 30) */
  needsValue?: boolean;
  /** 임계값 옆에 붙일 단위/설명 */
  valueLabel?: string;
  /** 임계값 기본값 */
  defaultValue?: number;
}

/** Entry Rules 32개+ - 카테고리: Trend, Momentum, MeanReversion, Volatility, Breakout, Volume, PriceAction */
export const ENTRY_INDICATORS: IndicatorOption[] = [
  { id: 'RSI', label: 'RSI Oversold Reversal', category: 'Momentum', params: [{ key: 'period', label: '기간', default: 14 }, { key: 'oversold', label: '과매도', default: 30 }, { key: 'overbought', label: '과매수', default: 70 }, { key: 'requireRebound', label: '반등필수', default: true, type: 'checkbox' }], conditions: [{ value: '<', label: '미만' }, { value: '>', label: '초과' }] },
  { id: 'RSI_CENTERLINE_CROSS_UP', label: 'RSI Centerline Cross Up', category: 'Momentum', params: [{ key: 'period', label: '기간', default: 14 }], conditions: [{ value: 'crossesAbove', label: '상향 돌파' }] },
  { id: 'SMA_CROSSOVER', label: 'SMA Crossover', category: 'Trend', params: [{ key: 'shortPeriod', label: '단기', default: 5 }, { key: 'longPeriod', label: '장기', default: 20 }, { key: 'maType', label: 'MA타입', default: 'SMA', type: 'select', options: [{ value: 'SMA', label: 'SMA' }, { value: 'EMA', label: 'EMA' }] }], conditions: [{ value: 'crossover', label: '상향 돌파' }] },
  { id: 'EMA_CROSSOVER', label: 'EMA Crossover', category: 'Trend', params: [{ key: 'shortPeriod', label: '단기', default: 5 }, { key: 'longPeriod', label: '장기', default: 20 }], conditions: [{ value: 'crossover', label: '상향 돌파' }] },
  { id: 'PRICE_CROSSES_ABOVE_SMA', label: 'Price Crosses Above SMA', category: 'Trend', params: [{ key: 'period', label: '기간', default: 20 }, { key: 'maType', label: 'MA타입', default: 'SMA', type: 'select', options: [{ value: 'SMA', label: 'SMA' }, { value: 'EMA', label: 'EMA' }] }], conditions: [{ value: 'crossesAbove', label: '상향 돌파' }] },
  { id: 'PRICE_CROSSES_ABOVE_EMA', label: 'Price Crosses Above EMA', category: 'Trend', params: [{ key: 'period', label: '기간', default: 20 }], conditions: [{ value: 'crossesAbove', label: '상향 돌파' }] },
  { id: 'GOLDEN_CROSS', label: 'Golden Cross (50/200)', category: 'Trend', params: [], conditions: [{ value: 'crossover', label: '골든크로스' }] },
  { id: 'PRICE_ABOVE_MA_TREND', label: 'Price Above MA Trend', category: 'Trend', params: [{ key: 'period', label: '기간', default: 50 }], conditions: [{ value: '>', label: '초과' }] },
  { id: 'STOCH_OVERSOLD_REBOUND', label: 'Stochastic Oversold Rebound', category: 'Momentum', params: [{ key: 'kPeriod', label: '%K 기간', default: 14 }, { key: 'dPeriod', label: '%D 기간', default: 3 }, { key: 'oversold', label: '과매도', default: 20 }], conditions: [{ value: 'crossesAbove', label: '상향 돌파' }] },
  { id: 'STOCH_K_CROSSES_ABOVE_D', label: 'Stoch %K Crosses Above %D', category: 'Momentum', params: [{ key: 'kPeriod', label: '%K 기간', default: 14 }, { key: 'dPeriod', label: '%D 기간', default: 3 }], conditions: [{ value: 'crossesAbove', label: '상향 돌파' }] },
  { id: 'MACD_CROSSES_ABOVE_SIGNAL', label: 'MACD Cross Above Signal', category: 'Momentum', params: [{ key: 'fastPeriod', label: 'Fast', default: 12 }, { key: 'slowPeriod', label: 'Slow', default: 26 }, { key: 'signalPeriod', label: 'Signal', default: 9 }], conditions: [{ value: 'crossesAbove', label: '상향 돌파' }] },
  { id: 'MACD_CROSSES_ABOVE_ZERO', label: 'MACD Cross Above Zero', category: 'Momentum', params: [{ key: 'fastPeriod', label: 'Fast', default: 12 }, { key: 'slowPeriod', label: 'Slow', default: 26 }], conditions: [{ value: 'crossesAbove', label: '상향 돌파' }] },
  { id: 'ROC_TURNS_POSITIVE', label: 'ROC Turns Positive', category: 'Momentum', params: [{ key: 'period', label: '기간', default: 10 }], conditions: [{ value: 'crossesAbove', label: '0 상향 돌파' }] },
  { id: 'MOMENTUM_ABOVE_THRESHOLD', label: 'Momentum Above Threshold', category: 'Momentum', params: [{ key: 'period', label: '기간', default: 10 }, { key: 'threshold', label: '임계값', default: 0 }], conditions: [{ value: '>', label: '초과' }] },
  { id: 'BOLLINGER_LOWER_REBOUND', label: 'BB Lower Band Rebound', category: 'MeanReversion', params: [{ key: 'period', label: '기간', default: 20 }, { key: 'stdDev', label: '표준편차', default: 2, step: 0.1 }], conditions: [{ value: 'touchRebound', label: '반등' }] },
  { id: 'CCI_CROSSES_ABOVE_100', label: 'CCI Crosses Above -100', category: 'MeanReversion', params: [{ key: 'period', label: '기간', default: 20 }], conditions: [{ value: 'crossesAbove', label: '상향 돌파' }] },
  { id: 'CCI_CROSSES_ABOVE_ZERO', label: 'CCI Crosses Above 0', category: 'MeanReversion', params: [{ key: 'period', label: '기간', default: 20 }], conditions: [{ value: 'crossesAbove', label: '상향 돌파' }] },
  { id: 'BOLLINGER_SQUEEZE_BREAKOUT', label: 'Bollinger Squeeze Breakout', category: 'Volatility', params: [{ key: 'period', label: '기간', default: 20 }, { key: 'stdDev', label: '표준편차', default: 2 }, { key: 'expansionRatio', label: '팽창 비율', default: 1.2, step: 0.1 }], conditions: [] },
  { id: 'ATR_EXPANSION_BREAKOUT', label: 'ATR Expansion Breakout', category: 'Volatility', params: [{ key: 'atrPeriod', label: 'ATR 기간', default: 14 }, { key: 'lookbackPeriod', label: '비교 기간', default: 10 }, { key: 'expansionRatio', label: '팽창 비율', default: 1.2, step: 0.1 }], conditions: [] },
  { id: 'ADX_TREND_STRENGTH', label: 'ADX Trend Strength', category: 'Volatility', params: [{ key: 'period', label: '기간', default: 14 }, { key: 'threshold', label: '임계값', default: 25 }], conditions: [{ value: '>', label: '초과' }] },
  { id: 'BREAKOUT', label: 'Breakout', category: 'Breakout', params: [{ key: 'lookbackPeriod', label: '기간', default: 20 }, { key: 'breakoutConfirmPct', label: '확인%', default: 0, step: 0.01 }, { key: 'useCloseOnly', label: '종가만', default: true, type: 'checkbox' }], conditions: [] },
  { id: 'DONCHIAN_BREAKOUT', label: 'Donchian Breakout', category: 'Breakout', params: [{ key: 'lookbackPeriod', label: '기간', default: 20 }], conditions: [] },
  { id: 'N_DAY_BREAKOUT_20', label: '20-day Breakout', category: 'Breakout', params: [], conditions: [] },
  { id: 'N_DAY_BREAKOUT_55', label: '55-day Breakout', category: 'Breakout', params: [], conditions: [] },
  { id: 'HIGHER_HIGH_BREAKOUT', label: 'Higher High Breakout', category: 'Breakout', params: [{ key: 'lookbackPeriod', label: '기간', default: 10 }], conditions: [] },
  { id: 'INSIDE_BAR_BREAKOUT', label: 'Inside Bar Breakout', category: 'Breakout', params: [], conditions: [] },
  { id: 'VOLUME_SPIKE_BREAKOUT', label: 'Volume Spike', category: 'Volume', params: [{ key: 'lookbackPeriod', label: '기간', default: 20 }, { key: 'minRatio', label: '최소 비율', default: 1.5, step: 0.1 }], conditions: [] },
  { id: 'OBV_RISING', label: 'OBV Rising', category: 'Volume', params: [{ key: 'lookbackPeriod', label: '기간', default: 5 }], conditions: [{ value: '>', label: '상승' }] },
  { id: 'BB_MEAN_REVERSION', label: 'BB Mean Reversion (Cross Above Middle)', category: 'MeanReversion', params: [{ key: 'period', label: '기간', default: 20 }, { key: 'stdDev', label: '표준편차', default: 2 }], conditions: [{ value: 'crossesAbove', label: '상향 돌파' }] },
  { id: 'PRICE_BREAKOUT_ABOVE_HH', label: 'Price Breakout (Custom Period)', category: 'Breakout', params: [{ key: 'lookbackPeriod', label: '기간', default: 20 }], conditions: [] },
  { id: 'EMA_50_200_ALIGN', label: 'EMA 50 above 200 (Trend Align)', category: 'Trend', params: [{ key: 'shortPeriod', label: '단기', default: 50 }, { key: 'longPeriod', label: '장기', default: 200 }], conditions: [{ value: '>', label: '단기>장기' }] },

  // === 차트 패턴 (상승/반전 - Entry용) ===
  {
    id: 'ASCENDING_TRIANGLE', label: '상승 삼각형', category: 'ChartPattern',
    params: [
      { key: 'lookbackBars', label: '탐색 봉수', default: 30 },
      { key: 'minTouches', label: '최소 터치수', default: 3 },
      { key: 'flatTolerancePct', label: '저항선 허용%', default: 0.5, step: 0.1 },
      { key: 'breakoutConfirmPct', label: '돌파 확인%', default: 0.2, step: 0.1 },
    ],
    conditions: [],
  },
  {
    id: 'BULL_FLAG', label: '상승 플래그', category: 'ChartPattern',
    params: [
      { key: 'poleMinGainPct', label: '깃대 최소 상승%', default: 10, step: 0.5 },
      { key: 'poleMaxBars', label: '깃대 최대 봉수', default: 10 },
      { key: 'flagMaxBars', label: '깃발 최대 봉수', default: 15 },
      { key: 'flagMaxRetracePct', label: '깃발 최대 되돌림%', default: 38, step: 1 },
    ],
    conditions: [],
  },
  {
    id: 'BULL_PENNANT', label: '상승 페넌트', category: 'ChartPattern',
    params: [
      { key: 'poleMinGainPct', label: '깃대 최소 상승%', default: 10, step: 0.5 },
      { key: 'pennantMinBars', label: '페넌트 최소 봉수', default: 5 },
      { key: 'pennantMaxBars', label: '페넌트 최대 봉수', default: 20 },
      { key: 'convergenceRatio', label: '수렴 비율', default: 0.5, step: 0.05 },
    ],
    conditions: [],
  },
  {
    id: 'CUP_AND_HANDLE', label: '컵앤핸들', category: 'ChartPattern',
    params: [
      { key: 'cupMinBars', label: '컵 최소 봉수', default: 20 },
      { key: 'cupMaxBars', label: '컵 최대 봉수', default: 130 },
      { key: 'cupDepthMinPct', label: '컵 최소 깊이%', default: 12, step: 0.5 },
      { key: 'cupDepthMaxPct', label: '컵 최대 깊이%', default: 33, step: 0.5 },
      { key: 'handleMaxBars', label: '핸들 최대 봉수', default: 20 },
      { key: 'handleMaxDepthPct', label: '핸들 최대 깊이%', default: 12, step: 0.5 },
    ],
    conditions: [],
  },
  {
    id: 'SYMMETRICAL_TRIANGLE_UP', label: '대칭삼각수렴(상방)', category: 'ChartPattern',
    params: [
      { key: 'lookbackBars', label: '탐색 봉수', default: 30 },
      { key: 'minTouches', label: '최소 터치수', default: 4 },
      { key: 'convergenceRatio', label: '수렴 비율', default: 0.5, step: 0.05 },
      { key: 'breakoutConfirmPct', label: '돌파 확인%', default: 0.3, step: 0.1 },
    ],
    conditions: [],
  },
  {
    id: 'DOUBLE_BOTTOM', label: '쌍바닥', category: 'ChartPattern',
    params: [
      { key: 'lookbackBars', label: '탐색 봉수', default: 60 },
      { key: 'bottomTolerancePct', label: '바닥 일치 허용%', default: 2.0, step: 0.1 },
      { key: 'minBarsBetween', label: '바닥 간 최소 봉수', default: 10 },
      { key: 'neckLineBreakConfirm', label: '넥라인 돌파 확인%', default: 0.5, step: 0.1 },
    ],
    conditions: [],
  },
  {
    id: 'TRIPLE_BOTTOM', label: '삼중바닥', category: 'ChartPattern',
    params: [
      { key: 'lookbackBars', label: '탐색 봉수', default: 90 },
      { key: 'bottomTolerancePct', label: '바닥 일치 허용%', default: 2.0, step: 0.1 },
      { key: 'minBarsBetween', label: '바닥 간 최소 봉수', default: 8 },
      { key: 'neckLineBreakConfirm', label: '넥라인 돌파 확인%', default: 0.5, step: 0.1 },
    ],
    conditions: [],
  },
  {
    id: 'FALLING_WEDGE', label: '하락 쐐기', category: 'ChartPattern',
    params: [
      { key: 'lookbackBars', label: '탐색 봉수', default: 30 },
      { key: 'minTouches', label: '최소 터치수', default: 4 },
      { key: 'convergenceRatio', label: '수렴 비율', default: 0.5, step: 0.05 },
      { key: 'breakoutConfirmPct', label: '돌파 확인%', default: 0.3, step: 0.1 },
    ],
    conditions: [],
  },
  {
    id: 'INVERSE_HEAD_AND_SHOULDERS', label: '역헤드앤숄더', category: 'ChartPattern',
    params: [
      { key: 'lookbackBars', label: '탐색 봉수', default: 80 },
      { key: 'shoulderTolerancePct', label: '어깨 대칭 허용%', default: 5.0, step: 0.5 },
      { key: 'headDepthMinPct', label: '머리 추가 깊이%', default: 3, step: 0.5 },
      { key: 'neckLineBreakConfirm', label: '넥라인 돌파 확인%', default: 0.5, step: 0.1 },
    ],
    conditions: [],
  },
  {
    id: 'ROUNDING_BOTTOM', label: '라운드 바텀', category: 'ChartPattern',
    params: [
      { key: 'lookbackBars', label: '탐색 봉수', default: 60 },
      { key: 'curveSmoothBars', label: '곡선 평활 기간', default: 20 },
      { key: 'maxDeviationPct', label: '곡선 이탈 허용%', default: 3, step: 0.5 },
      { key: 'breakoutConfirmPct', label: '돌파 확인%', default: 0.5, step: 0.1 },
    ],
    conditions: [],
  },
  // 기업가치 지표: 주가에 연동되어 봉마다 값이 변하므로 진입 타이밍 조건으로 쓸 수 있다.
  {
    id: 'PER',
    label: 'PER (주가수익비율)',
    category: 'Valuation',
    params: [],
    needsValue: true,
    defaultValue: 30,
    valueLabel: '배',
    conditions: [
      { value: '<=', label: '이하 (저평가 시 매수)' },
      { value: '<', label: '미만' },
      { value: '>=', label: '이상' },
      { value: '>', label: '초과' },
    ],
  },
  {
    id: 'EPS',
    label: 'EPS (주당순이익)',
    category: 'Valuation',
    params: [],
    needsValue: true,
    defaultValue: 1,
    valueLabel: '달러',
    conditions: [
      { value: '>=', label: '이상' },
      { value: '>', label: '초과' },
      { value: '<=', label: '이하' },
      { value: '<', label: '미만' },
    ],
  },
];

/** Exit Rules 32개+ */
export const EXIT_INDICATORS: IndicatorOption[] = [
  { id: 'STOP_LOSS', label: 'Fixed Stop Loss', category: 'Fixed', params: [{ key: 'value', label: '손절%', default: 5 }], conditions: [] },
  { id: 'TAKE_PROFIT', label: 'Fixed Take Profit', category: 'Fixed', params: [{ key: 'value', label: '익절%', default: 15 }], conditions: [] },
  { id: 'TRAILING_STOP', label: 'Trailing Stop', category: 'Fixed', params: [{ key: 'value', label: '%', default: 5 }], conditions: [] },
  { id: 'ATR_TRAILING_STOP', label: 'ATR Trailing Stop', category: 'ATR', params: [{ key: 'atrPeriod', label: 'ATR 기간', default: 14 }, { key: 'atrMultiplier', label: '배수', default: 2, step: 0.1 }], conditions: [] },
  { id: 'ATR_STOP', label: 'ATR Stop', category: 'ATR', params: [{ key: 'atrPeriod', label: 'ATR 기간', default: 14 }, { key: 'atrMultiplier', label: '배수', default: 2, step: 0.1 }], conditions: [] },
  { id: 'CHANDELIER_EXIT', label: 'Chandelier Exit', category: 'ATR', params: [{ key: 'atrPeriod', label: 'ATR 기간', default: 14 }, { key: 'atrMultiplier', label: '배수', default: 2.5, step: 0.1 }], conditions: [] },
  { id: 'RSI', label: 'RSI Overbought', category: 'Indicator', params: [{ key: 'period', label: '기간', default: 14 }, { key: 'overbought', label: '과매수', default: 70 }], conditions: [{ value: '>', label: '초과' }] },
  { id: 'RSI_DROPS_BELOW', label: 'RSI Drops Below', category: 'Indicator', params: [{ key: 'period', label: '기간', default: 14 }, { key: 'threshold', label: '임계값', default: 50 }], conditions: [{ value: 'crossesBelow', label: '하향 돌파' }] },
  { id: 'SMA_CROSSOVER', label: 'MA Cross Down', category: 'Indicator', params: [{ key: 'shortPeriod', label: '단기', default: 5 }, { key: 'longPeriod', label: '장기', default: 20 }], conditions: [{ value: 'crossunder', label: '하향 돌파' }] },
  { id: 'MACD_BEARISH_CROSS', label: 'MACD Bearish Crossover', category: 'Indicator', params: [{ key: 'fastPeriod', label: 'Fast', default: 12 }, { key: 'slowPeriod', label: 'Slow', default: 26 }, { key: 'signalPeriod', label: 'Signal', default: 9 }], conditions: [] },
  { id: 'MACD_BELOW_ZERO', label: 'MACD Below Zero', category: 'Indicator', params: [{ key: 'fastPeriod', label: 'Fast', default: 12 }, { key: 'slowPeriod', label: 'Slow', default: 26 }], conditions: [] },
  { id: 'STOCH_OVERBOUGHT_CROSS', label: 'Stoch Overbought Cross Down', category: 'Indicator', params: [{ key: 'kPeriod', label: '%K 기간', default: 14 }, { key: 'dPeriod', label: '%D 기간', default: 3 }], conditions: [] },
  { id: 'PRICE_CLOSES_BELOW_SMA', label: 'Price Closes Below SMA', category: 'Indicator', params: [{ key: 'period', label: '기간', default: 20 }], conditions: [] },
  { id: 'PRICE_CLOSES_BELOW_EMA', label: 'Price Closes Below EMA', category: 'Indicator', params: [{ key: 'period', label: '기간', default: 20 }], conditions: [] },
  { id: 'BOLLINGER_UPPER_TOUCH', label: 'BB Upper Band Touch', category: 'Indicator', params: [{ key: 'period', label: '기간', default: 20 }, { key: 'stdDev', label: '표준편차', default: 2 }], conditions: [] },
  { id: 'CCI_DROPS_BELOW_100', label: 'CCI Drops Below 100', category: 'Indicator', params: [{ key: 'period', label: '기간', default: 20 }], conditions: [] },
  { id: 'CCI_DROPS_BELOW_ZERO', label: 'CCI Drops Below 0', category: 'Indicator', params: [{ key: 'period', label: '기간', default: 20 }], conditions: [] },
  { id: 'ADX_WEAK_TREND', label: 'ADX Weak Trend', category: 'Indicator', params: [{ key: 'period', label: '기간', default: 14 }, { key: 'threshold', label: '임계값', default: 20 }], conditions: [] },
  { id: 'BREAKOUT', label: 'Breakout Reversal', category: 'Breakout', params: [{ key: 'lookbackPeriod', label: '기간', default: 20 }, { key: 'useCloseOnly', label: '종가만', default: true, type: 'checkbox' }], conditions: [] },
  { id: 'DONCHIAN_BREAKDOWN', label: 'Donchian Breakdown', category: 'Breakout', params: [{ key: 'lookbackPeriod', label: '기간', default: 20 }], conditions: [] },
  { id: 'MAX_BARS_HOLDING', label: 'Max Bars Holding', category: 'Time', params: [{ key: 'maxBars', label: '최대 바', default: 20 }], conditions: [] },
  { id: 'BOLLINGER_MEAN_REVERSION_EXIT', label: 'BB Mean Reversion Exit', category: 'Indicator', params: [{ key: 'period', label: '기간', default: 20 }, { key: 'stdDev', label: '표준편차', default: 2 }], conditions: [] },
  { id: 'EMA_CROSS_DOWN', label: 'EMA Cross Down', category: 'Indicator', params: [{ key: 'shortPeriod', label: '단기', default: 5 }, { key: 'longPeriod', label: '장기', default: 20 }], conditions: [] },
  { id: 'PRICE_BELOW_SMA_EXIT', label: 'Price Below SMA Exit', category: 'Indicator', params: [{ key: 'period', label: '기간', default: 20 }], conditions: [] },
  { id: 'RSI_OVERBOUGHT_EXIT', label: 'RSI Overbought Exit (alias)', category: 'Indicator', params: [{ key: 'period', label: '기간', default: 14 }, { key: 'overbought', label: '과매수', default: 70 }], conditions: [] },
  { id: 'MA_CROSS_DOWN', label: 'MA Cross Down (alias)', category: 'Indicator', params: [{ key: 'shortPeriod', label: '단기', default: 5 }, { key: 'longPeriod', label: '장기', default: 20 }], conditions: [] },
  { id: 'BREAKOUT_FAILURE', label: 'Breakout Failure', category: 'Breakout', params: [{ key: 'lookbackPeriod', label: '기간', default: 20 }], conditions: [] },
  { id: 'ATR_STOP_LOSS', label: 'ATR Stop Loss (alias)', category: 'ATR', params: [{ key: 'atrPeriod', label: 'ATR 기간', default: 14 }, { key: 'atrMultiplier', label: '배수', default: 2 }], conditions: [] },

  // === 차트 패턴 (하락/반전 - Exit용) ===
  {
    id: 'DESCENDING_TRIANGLE', label: '하락 삼각형', category: 'ChartPattern',
    params: [
      { key: 'lookbackBars', label: '탐색 봉수', default: 30 },
      { key: 'minTouches', label: '최소 터치수', default: 3 },
      { key: 'flatTolerancePct', label: '지지선 허용%', default: 0.5, step: 0.1 },
      { key: 'breakdownConfirmPct', label: '이탈 확인%', default: 0.2, step: 0.1 },
    ],
    conditions: [],
  },
  {
    id: 'BEAR_FLAG', label: '하락 플래그', category: 'ChartPattern',
    params: [
      { key: 'poleMinDropPct', label: '깃대 최소 하락%', default: 10, step: 0.5 },
      { key: 'poleMaxBars', label: '깃대 최대 봉수', default: 10 },
      { key: 'flagMaxBars', label: '깃발 최대 봉수', default: 15 },
      { key: 'flagMaxBouncePct', label: '깃발 최대 반등%', default: 38, step: 1 },
    ],
    conditions: [],
  },
  {
    id: 'BEAR_PENNANT', label: '하락 페넌트', category: 'ChartPattern',
    params: [
      { key: 'poleMinDropPct', label: '깃대 최소 하락%', default: 10, step: 0.5 },
      { key: 'pennantMinBars', label: '페넌트 최소 봉수', default: 5 },
      { key: 'pennantMaxBars', label: '페넌트 최대 봉수', default: 20 },
      { key: 'convergenceRatio', label: '수렴 비율', default: 0.5, step: 0.05 },
    ],
    conditions: [],
  },
  {
    id: 'RISING_WEDGE', label: '상승 쐐기 (반전)', category: 'ChartPattern',
    params: [
      { key: 'lookbackBars', label: '탐색 봉수', default: 30 },
      { key: 'minTouches', label: '최소 터치수', default: 4 },
      { key: 'convergenceRatio', label: '수렴 비율', default: 0.5, step: 0.05 },
      { key: 'breakdownConfirmPct', label: '이탈 확인%', default: 0.3, step: 0.1 },
    ],
    conditions: [],
  },
  {
    id: 'BROADENING_TOP', label: '브로드닝 탑', category: 'ChartPattern',
    params: [
      { key: 'lookbackBars', label: '탐색 봉수', default: 40 },
      { key: 'minTouches', label: '최소 터치수', default: 5 },
      { key: 'expansionRatio', label: '확장 비율', default: 1.5, step: 0.1 },
      { key: 'breakdownConfirmPct', label: '이탈 확인%', default: 0.5, step: 0.1 },
    ],
    conditions: [],
  },
  {
    id: 'DOUBLE_TOP', label: '쌍봉', category: 'ChartPattern',
    params: [
      { key: 'lookbackBars', label: '탐색 봉수', default: 60 },
      { key: 'topTolerancePct', label: '봉우리 일치 허용%', default: 2.0, step: 0.1 },
      { key: 'minBarsBetween', label: '봉우리 간 최소 봉수', default: 10 },
      { key: 'neckLineBreakConfirm', label: '넥라인 이탈 확인%', default: 0.5, step: 0.1 },
    ],
    conditions: [],
  },
  {
    id: 'TRIPLE_TOP', label: '삼중봉', category: 'ChartPattern',
    params: [
      { key: 'lookbackBars', label: '탐색 봉수', default: 90 },
      { key: 'topTolerancePct', label: '봉우리 일치 허용%', default: 2.0, step: 0.1 },
      { key: 'minBarsBetween', label: '봉우리 간 최소 봉수', default: 8 },
      { key: 'neckLineBreakConfirm', label: '넥라인 이탈 확인%', default: 0.5, step: 0.1 },
    ],
    conditions: [],
  },
  {
    id: 'HEAD_AND_SHOULDERS', label: '헤드앤숄더', category: 'ChartPattern',
    params: [
      { key: 'lookbackBars', label: '탐색 봉수', default: 80 },
      { key: 'shoulderTolerancePct', label: '어깨 대칭 허용%', default: 5.0, step: 0.5 },
      { key: 'headHeightMinPct', label: '머리 추가 높이%', default: 3, step: 0.5 },
      { key: 'neckLineBreakConfirm', label: '넥라인 이탈 확인%', default: 0.5, step: 0.1 },
    ],
    conditions: [],
  },
  {
    id: 'ROUNDING_TOP', label: '라운드 탑', category: 'ChartPattern',
    params: [
      { key: 'lookbackBars', label: '탐색 봉수', default: 60 },
      { key: 'curveSmoothBars', label: '곡선 평활 기간', default: 20 },
      { key: 'maxDeviationPct', label: '곡선 이탈 허용%', default: 3, step: 0.5 },
      { key: 'breakdownConfirmPct', label: '이탈 확인%', default: 0.5, step: 0.1 },
    ],
    conditions: [],
  },
  {
    id: 'DIAMOND_TOP', label: '다이아몬드 탑', category: 'ChartPattern',
    params: [
      { key: 'lookbackBars', label: '탐색 봉수', default: 50 },
      { key: 'expansionBars', label: '확장 단계 봉수', default: 20 },
      { key: 'contractionBars', label: '수축 단계 봉수', default: 20 },
      { key: 'breakdownConfirmPct', label: '이탈 확인%', default: 0.5, step: 0.1 },
    ],
    conditions: [],
  },
  // 기업가치 기반 청산 (예: 고평가 구간 진입 시 매도)
  {
    id: 'PER',
    label: 'PER (주가수익비율)',
    category: 'Valuation',
    params: [],
    needsValue: true,
    defaultValue: 40,
    valueLabel: '배',
    conditions: [
      { value: '>=', label: '이상 (고평가 시 매도)' },
      { value: '>', label: '초과' },
      { value: '<=', label: '이하' },
      { value: '<', label: '미만' },
    ],
  },
];

export const FILTER_INDICATORS: IndicatorOption[] = [
  {
    id: 'PRICE_ABOVE_SMA',
    label: 'Price Above SMA',
    params: [
      { key: 'period', label: '기간', default: 200 },
      { key: 'maType', label: 'MA타입', default: 'SMA', type: 'select', options: [{ value: 'SMA', label: 'SMA' }, { value: 'EMA', label: 'EMA' }] },
    ],
    conditions: [],
  },
  {
    id: 'VOLUME',
    label: 'Volume Filter',
    params: [
      { key: 'lookbackPeriod', label: '기간', default: 20 },
      { key: 'minRatio', label: '최소 비율', default: 1, step: 0.1 },
    ],
    conditions: [],
  },
];

function getDefaults(schema: ParamSchema[]): Record<string, number | string | boolean> {
  const out: Record<string, number | string | boolean> = {};
  for (const p of schema) {
    out[p.key] = p.default;
  }
  return out;
}

/*
 * TA-Lib 함수 160종(출력 기준 179개)은 생성 파일에서 붙인다.
 * 진입/청산/필터 어디에나 같은 지표를 쓸 수 있어 세 목록에 모두 넣는다.
 * 기존 지표 id 는 그대로 두고 'TALIB:' 접두어로 구분한다 —
 * 접두어 없는 지표는 예전 계산식이라 값이 다를 수 있다.
 */
ENTRY_INDICATORS.push(...TALIB_INDICATORS);
EXIT_INDICATORS.push(...TALIB_INDICATORS);
FILTER_INDICATORS.push(...TALIB_INDICATORS);

export function getDefaultRule(indicatorId: string, schemaKey: 'entry' | 'exit' | 'filter'): import('../types').RuleDefinition {
  const list = schemaKey === 'entry' ? ENTRY_INDICATORS : schemaKey === 'exit' ? EXIT_INDICATORS : FILTER_INDICATORS;
  const opt = list.find((x) => x.id === indicatorId) || list[0];
  const params = getDefaults(opt.params) as Record<string, number | string | boolean>;
  const condition = opt.conditions[0]?.value;
  const value = params['value'];
  if (typeof value === 'number') {
    const { value: _, ...rest } = params;
    return { indicator: opt.id, params: rest, condition, value };
  }
  // params에 value가 없어도 임계값을 쓰는 지표(PER 등)는 기본값을 채워준다
  if (opt.needsValue) {
    return { indicator: opt.id, params, condition, value: opt.defaultValue ?? 0 };
  }
  return { indicator: opt.id, params, condition, value: undefined };
}
