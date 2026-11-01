export interface BarDto {
  timestamp: string;
  open: number;
  high: number;
  low: number;
  close: number;
  volume: number;
}

export interface StrategyParamsDto {
  strategyType: string;
  params?: Record<string, unknown>;  // 단일 전략: number/string, COMPOSED: entryRule/exitRule/filters 등
}

export interface BacktestConfigDto {
  initialCapital?: number;
  feeRate?: number;
  slippageRate?: number;
  leverage?: number;
  maintenanceMarginRate?: number;
  liquidationMarginLevel?: number;
  borrowFeeRateAnnual?: number;
}

export interface RiskConfigDto {
  perSymbolLossLimit?: number;
  dailyLossLimit?: number;
  dailyLossLimitPct?: number;
  consecutiveLossLimit?: number;
  volatilityThreshold?: number;
  volatilitySpikeMultiplier?: number;
  maxPositionCount?: number;
  maxSymbolWeightPct?: number;
  maxSectorWeightPct?: number;
  blockedRegimes?: string[];
  portfolioMddLimitPct?: number;
  portfolioMddForceExit?: boolean;
  circuitBreakerDailyLossPct?: number;
  circuitBreakerMddPct?: number;
  regimeLookback?: number;
  volatilityLookback?: number;
}

export interface RegimeConfigDto {
  enabled?: boolean;
  trendStrategyType?: string;
  trendParams?: Record<string, number>;
  meanReversionStrategyType?: string;
  meanReversionParams?: Record<string, number>;
  maPeriod?: number;
  volatilityThreshold?: number;
}

/** 봉 타입 (표준화). interval 우선, 없으면 timeframe 사용 */
export type BacktestInterval = '1m' | '5m' | '15m' | '30m' | '1h' | '4h' | '1d' | '1w';

export interface BacktestRequestDto {
  strategy: StrategyParamsDto;
  /** bars가 비어있으면 symbol+interval+startDate+endDate로 시장데이터 로드 */
  bars?: BarDto[];
  config?: BacktestConfigDto;
  riskConfig?: RiskConfigDto | null;
  regimeConfig?: RegimeConfigDto | null;
  eventDrivenMode?: boolean;
  includeDebugLog?: boolean;
  /** 시장 데이터 모드 */
  symbol?: string;
  /** 봉 타입. 권장: 1m | 5m | 15m | 30m | 1h | 4h | 1d | 1w */
  interval?: string;
  /** @deprecated interval 사용 권장 */
  timeframe?: string;
  startDate: string;
  endDate: string;
}

/** 단일 전략 백테스트(동기) - 시장데이터 전용 요청 DTO */
export interface SingleMarketBacktestRequestDto {
  strategy: StrategyParamsDto;
  config?: BacktestConfigDto;
  /** 일반 전략: 필수. BUILDER 전략: 미지정(서버에서 유니버스로 해석) 가능 */
  symbol?: string;
  /** 봉 타입 */
  interval: BacktestInterval;
  startDate: string;
  endDate: string;
  /**
   * (추가) 유니버스 선택 정보(섹터/산업)를 백테스트 요청과 함께 전송.
   * - 수정 전: 프론트 요청 body에 섹터/산업 정보가 포함되지 않아 서버에서 유니버스 해석이 누락될 수 있었음
   * - 수정 후: 선택된 섹터/산업 목록을 명시적으로 포함(서버가 필요 시 사용, 불필요하면 무시 가능)
   */
  selectedSectors?: string[];
  selectedIndustries?: string[];
}

export interface SymbolInfo {
  ticker: string;
  name: string;
  exchange?: string;
}

export interface MarketContextDto {
  symbol: string;
  timeframe: string;
  startDate: string;
  endDate: string;
  loadedBarCount: number;
  dataSource: string;
  resampledFromTf?: string | null;
  /** 실제 로드된 첫 timestamp */
  actualLoadedStart?: string | null;
  /** 실제 로드된 마지막 timestamp */
  actualLoadedEnd?: string | null;
  /** 가격 모드: raw / synthetic / split-adjusted */
  priceMode?: string | null;
  /** 마지막 캔들 close (summary와 일치 검증용) */
  lastCandleClose?: number | null;
}

export interface BacktestCompareRequestDto {
  strategies: StrategyParamsDto[];
  /** bars 또는 symbol+timeframe+startDate+endDate 중 하나 필수 */
  bars?: BarDto[];
  config?: BacktestConfigDto;
  symbol?: string;
  timeframe?: string;
  startDate?: string;
  endDate?: string;
}

export interface MultiSymbolBacktestRequestDto {
  symbols: string[];
  timeframe: string;
  startDate: string;
  endDate: string;
  strategy: StrategyParamsDto;
  config?: BacktestConfigDto;
  riskConfig?: RiskConfigDto | null;
  regimeConfig?: RegimeConfigDto | null;
}

export interface MultiSymbolBacktestResponseDto {
  results: BacktestResponseDto[];
}

export interface TradeDto {
  symbol: string;
  side: string;
  entryTime: string;
  exitTime: string;
  entryPrice: number;
  exitPrice: number;
  quantity: number;
  pnl: number;
  pnlPct: number;
  entryFee: number;
  exitFee: number;
  borrowFee: number;
  holdingDays: number;
  isForceClose?: boolean;
  status?: string;
}

export interface ExtendedMetricsDto {
  cagrPct: number;
  sortinoRatio: number;
  calmarRatio: number;
  expectancy: number;
  averageWin: number;
  averageLoss: number;
  averageWinPct?: number;
  averageLossPct?: number;
  payoffRatio: number;
  recoveryFactor: number;
  exposurePct: number;
  avgHoldingPeriodDays: number;
  monthlyReturns: Record<string, number>;
  yearlyReturns: Record<string, number>; // year as string key in JSON
}

export interface AppliedOptions {
  async?: boolean;
  eventDriven?: boolean;
  debugLog?: boolean;
  risk?: boolean;
  regime?: boolean;
  dataSource?: string;
}

export interface ValidationErrorDto {
  line: number;
  column: number;
  code: string;
  message: string;
}

export interface ValidationSummaryDto {
  valid: boolean;
  totalRows: number;
  parsedRows: number;
  errors: ValidationErrorDto[];
  message: string;
}

export interface RiskSummaryDto {
  blockCount: number;
  forceExitCount: number;
  triggeredRules: string[];
}

export interface RegimeSummaryDto {
  regimeChangeCount: number;
  regimeDistribution: Record<string, number>;
}

export interface DebugSummaryDto {
  totalEntries: number;
  truncated: boolean;
  eventTypeCounts: Record<string, number>;
}

export interface CandleDto {
  timestamp: string;
  open: number;
  high: number;
  low: number;
  close: number;
  volume: number;
}

export interface TradeMarkerDto {
  timestamp: string;
  side: string;
  price: number;
  quantity: number;
  tradeIndex: number;
  label: string;
}

export interface TradeLogDto {
  tradeId: string;
  entryTime: string;
  exitTime: string;
  entryPrice: number;
  exitPrice: number;
  quantity: number;
  grossPnl: number;
  netPnl: number;
  returnPercent: number;
  barsHeld: number;
  mfePercent?: number | null;
  maePercent?: number | null;
  exitReason: string;
  side: string;
}

export interface EquityPointDto {
  timestamp: string;
  equity: number;
  cash: number;
  positionValue: number;
  drawdownPercent: number;
}

export interface DrawdownPointDto {
  timestamp: string;
  drawdownPercent: number;
}

/** 자본/사이징으로 거부된 진입 시도 1건 */
export interface RejectedEntryDto {
  timestamp: string | null;
  rawFillPrice: number;
  availableCash: number;
  positionSizingMode: string | null;
  positionSizeValue: number | null;
  calculatedQuantity: number;
  estimatedGrossCost: number;
  estimatedCommission: number;
  estimatedTotalCost: number;
  rejectedReason: string;
  explanation: string | null;
}

export interface BacktestDiagnosticsDto {
  /** 전략이 발생시킨 진입 신호 횟수 (체결 전) */
  rawEntrySignalCount: number;
  /** 전략이 발생시킨 청산 신호 횟수 (체결 전) */
  rawExitSignalCount: number;
  /** 실제 진입 체결 횟수 */
  signalCountEntry: number;
  /** 실제 청산 체결 횟수 */
  signalCountExit: number;
  /** warmup 구간으로 스킵된 진입 신호 */
  skippedSignalsByWarmup: number;
  /** 자본/사이징 부족으로 스킵된 진입 신호 */
  skippedSignalsByCapital: number;
  fillPolicy: string;
  intrabarConflictPolicy: string;
  /** 최근 거부된 진입 시도 (상세 사유) */
  recentRejectedEntries?: RejectedEntryDto[];
  warnings: string[];
  /** 자본/사이징 요약 (표시용) */
  initialCapital?: number | null;
  positionSizingMode?: string | null;
  positionSizeValue?: number | null;
}

export interface BacktestResponseDto {
  strategyName: string;
  totalReturn: number;
  winRate: number;
  maxDrawdown: number;
  sharpeRatio: number;
  tradeCount: number;
  equityCurve: number[];
  extendedMetrics?: ExtendedMetricsDto | null;
  trades?: TradeDto[];
  candleSeries?: CandleDto[];
  tradeMarkers?: TradeMarkerDto[];
  appliedOptions?: AppliedOptions | null;
  validationSummary?: ValidationSummaryDto | null;
  riskSummary?: RiskSummaryDto | null;
  regimeSummary?: RegimeSummaryDto | null;
  debugSummary?: DebugSummaryDto | null;
  marketContext?: MarketContextDto | null;
  tradeLogs?: TradeLogDto[];
  equityCurvePoints?: EquityPointDto[];
  drawdownCurve?: DrawdownPointDto[];
  diagnostics?: BacktestDiagnosticsDto | null;
  warmupBars?: number | null;
  dataRangeActual?: string | null;
  usedResolvedSymbols?: string[] | null;
  virtualEtfSummary?: VirtualEtfSummaryDto | null;
}

export interface EventDrivenBacktestRequestDto {
  request: BacktestRequestDto;
  includeDebugLog?: boolean;
}

export interface EventDrivenBacktestResponseDto {
  result: BacktestResponseDto;
  debugLog?: Record<string, unknown>;
}

export interface BenchmarkAnalyzeRequestDto {
  strategyEquityCurve: number[];
  benchmarkEquityCurve?: number[];
  benchmarkPeriodReturns?: number[];
  initialCapital?: number;
  bars?: BarDto[];
}

export interface BenchmarkAnalyzeResponseDto {
  strategyEquityCurve: number[];
  benchmarkEquityCurve: number[];
  strategyPeriodReturns: number[];
  benchmarkPeriodReturns: number[];
  excessReturns: number[];
  metrics: {
    alphaPct: number;
    beta: number;
    excessReturnPct: number;
    trackingErrorPct: number;
    informationRatio: number;
    strategyMaxDrawdownPct: number;
    benchmarkMaxDrawdownPct: number;
  };
  chartData: Array<{
    timestamp: string;
    strategyCumulativeReturnPct: number;
    benchmarkCumulativeReturnPct: number;
    strategyDrawdownPct: number;
    benchmarkDrawdownPct: number;
  }>;
}

export interface StrategyResultDto {
  strategyName: string;
  totalReturn: number;
  winRate: number;
  maxDrawdown: number;
  sharpeRatio: number;
  tradeCount: number;
}

export interface BacktestCompareResponseDto {
  results: BacktestResponseDto[];
}

export interface StrategyInfoDto {
  id: string;
  name: string;
  description?: string;
  paramNames?: string[];
  source?: 'builtin' | 'user';
}

export interface RuleDefinition {
  indicator: string;
  params: Record<string, number | string | boolean>;
  condition?: string;
  value?: number;
  /** 이 규칙을 추가할 때 선택한 결합 방식 (두 번째 규칙부터 적용) */
  combineMode?: RuleCombineMode;
}

export type RuleCombineMode = 'AND' | 'OR';

// UI에서 ALL 옵션은 제거하지만, 레거시 저장값/백엔드 호환을 위해 SECTOR/INDUSTRIES는 유지한다.
export type UniverseMode = 'SYMBOLS' | 'SECTORS' | 'SECTOR' | 'INDUSTRIES';

export type MarketCapGroup = 'TOP' | 'MID' | 'SMALL';

export interface VirtualEtfDto {
  enabled: boolean;
  basePrice: number;
  weighting: string;
  constituentCount: number;
  constituents: string[];
  displayName?: string;
  sourceType?: 'SECTOR' | 'INDUSTRY' | 'SECTOR_ANY' | 'INDUSTRY_SINGLE' | 'INDUSTRY_MULTI' | 'SECTOR_MULTI_MIXED';
}

export interface UniverseDto {
  mode: UniverseMode;
  symbols: string[];
  sectors: string[];
  industries?: string[];
   /** INDUSTRIES 모드에서 사용되는 단일 섹터 (sector ETF/industry ETF 공통) */
  selectedSector?: string;
  selectedIndustry?: string;
  marketCapGroup?: MarketCapGroup;
  useVirtualEtf?: boolean;
  virtualEtf?: VirtualEtfDto;
  /** 새 구조: 섹터별 industry/ANY/capGroup 선택 블록 (Phase1에서는 구조만 추가) */
  sectorIndustrySelections?: SectorIndustrySelectionDto[];
}

export interface SectorIndustrySelectionDto {
  sector: string;
  industries: string[];              // 'ANY' 포함 가능
  capGroup?: MarketCapGroup | null; // industries가 ['ANY']일 때만 의미 있음
}

export interface IndustryDto {
  sector: string;
  value: string;
  label: string;
  source: 'fallback' | 'finviz';
}

export interface VirtualEtfSummaryDto {
  sector: string;
  industry: string;
  marketCapGroup: string;
  constituents: string[];
  displayName: string;
  basePrice: number;
  weighting: string;
  sourceType:
    | 'SYMBOL_MULTI'
    | 'SECTOR'
    | 'INDUSTRY'
    | 'SECTOR_ANY'
    | 'INDUSTRY_SINGLE'
    | 'INDUSTRY_MULTI'
    | 'SECTOR_MULTI_MIXED';
  constituentCount: number;
  selectionSummary?: string | null;
  selectionBreakdown?: {
    sector: string;
    industries: string[];
    capGroup?: string | null;
    matchedSymbolCount: number;
    sourceType: string;
    warnings: string[];
  }[];
}

/** Entry/Exit 규칙 그룹 (그룹 내 AND, 그룹 간 OR) */
export interface RuleGroupDto {
  id: string;
  name: string;
  enabled: boolean;
  conditions: RuleDefinition[];
}

/** 리스크 관리 설정 */
export interface RiskManagementDto {
  stopLossPercent: number;
  takeProfitPercent: number;
  trailingStopPercent: number;
}

export type ValuationOperator = '>' | '>=' | '<' | '<=' | 'between' | 'topN' | 'bottomN';
export type ValuationCombine = 'AND' | 'OR';

export interface ValuationFilterItem {
  id: string;
  metric: string;
  operator: ValuationOperator;
  value?: number;
  minValue?: number;
  maxValue?: number;
  rankN?: number;
  weight?: number;
  sortDirection?: 'asc' | 'desc';
  nullHandling?: 'exclude' | 'include' | 'worst' | 'best';
  enabled: boolean;
}

/** 기업가치 전략 그룹 내 단일 조건 (그룹 내 AND). */
export interface ValuationCondition extends ValuationFilterItem {}

/** 기업가치 전략 그룹: 그룹 내 AND, 그룹 간 OR */
export interface ValuationStrategyGroup {
  id: string;
  name: string;
  enabled: boolean;
  conditions: ValuationCondition[];
}

export interface UserStrategyDefinition {
  id: string;
  name: string;
  description?: string;
  /** @deprecated entryRuleGroups 사용 권장 */
  entryRules: RuleDefinition[];
  entryCombine: RuleCombineMode;
  /** @deprecated exitRuleGroups 사용 권장 */
  exitRules: RuleDefinition[];
  exitCombine: RuleCombineMode;
  filters: RuleDefinition[];
  filterCombine: RuleCombineMode;
  stopLossPct: number;
  takeProfitPct: number;
  trailingStopPct: number;
  universe?: UniverseDto;
  /** @deprecated valuationStrategyGroups 사용 권장 */
  valuationFilters?: ValuationFilterItem[];
  /** @deprecated valuationStrategyGroups 사용 권장 */
  valuationCombine?: ValuationCombine;
  /** 기업가치 전략 그룹 (그룹 내 AND, 그룹 간 OR) */
  valuationStrategyGroups?: ValuationStrategyGroup[];
  /** Wizard: 그룹 내 AND, 그룹 간 OR */
  entryRuleGroups?: RuleGroupDto[];
  exitRuleGroups?: RuleGroupDto[];
  riskManagement?: RiskManagementDto;
  createdAt: number;
  updatedAt: number;
}

export interface UserStrategyRequestDto {
  name: string;
  description?: string;
  entryRules: RuleDefinition[];
  entryCombine?: RuleCombineMode;
  exitRules: RuleDefinition[];
  exitCombine?: RuleCombineMode;
  filters?: RuleDefinition[];
  filterCombine?: RuleCombineMode;
  stopLossPct?: number;
  takeProfitPct?: number;
  trailingStopPct?: number;
  universe?: UniverseDto;
  /** @deprecated valuationStrategyGroups 사용 */
  valuationFilters?: ValuationFilterItem[];
  /** @deprecated valuationStrategyGroups 사용 */
  valuationCombine?: ValuationCombine;
  /** 기업가치 전략 그룹 (그룹 내 AND, 그룹 간 OR) */
  valuationStrategyGroups?: ValuationStrategyGroup[];
  entryRuleGroups?: RuleGroupDto[];
  exitRuleGroups?: RuleGroupDto[];
  riskManagement?: RiskManagementDto;
}

export interface JobSubmitResponseDto {
  jobId: string;
}

export type BacktestJobStatus = 'PENDING' | 'RUNNING' | 'COMPLETED' | 'FAILED';
export type BacktestJobType = 'SINGLE' | 'COMPARE';

export interface JobStatusResponseDto {
  jobId: string;
  type: BacktestJobType;
  status: BacktestJobStatus;
  progress: number;
  createdAt: string;
  completedAt: string | null;
  errorLog: string | null;
}

export interface ProgressEvent {
  jobId: string;
  progress: number;
  status: string;
}

export interface OptimizationRequestDto {
  strategyType: string;
  bars: BarDto[];
  config?: BacktestConfigDto;
  searchType?: string;
  randomTrials?: number;
  topN?: number;
  trainRatio?: number;
  paramGrid?: Record<string, (number | string)[]>;
  /** BUILDER 타입일 때 strategyId */
  params?: Record<string, unknown>;
}

export interface OptimizationRunDto {
  params: Record<string, unknown>;
  inSample: MetricsSummaryDto;
  outOfSample: MetricsSummaryDto | null;
  inSampleScore: number;
  outOfSampleScore: number | null;
}

export interface MetricsSummaryDto {
  totalReturnPct: number;
  maxDrawdownPct: number;
  sharpeRatio: number;
  profitFactor: number;
  totalTrades: number;
}

export interface OptimizationResponseDto {
  results: OptimizationRunDto[];
}

export interface WalkForwardRequestDto {
  strategyType: string;
  bars: BarDto[];
  config?: BacktestConfigDto;
  windowType?: string;
  trainSize?: number;
  validationSize?: number;
  stepSize?: number;
  paramGrid?: Record<string, (number | string)[]>;
  /** BUILDER 타입일 때 strategyId */
  params?: Record<string, unknown>;
  /** GRID | RANDOM */
  searchType?: string;
  /** RANDOM 시 시도 수 */
  randomTrials?: number;
  /** 구간별 상위 N개 중 1개 선택 */
  topN?: number;
}

export interface WalkForwardPeriodDto {
  periodIndex: number;
  train: MetricsSummaryDto;
  validation: MetricsSummaryDto;
  /** 구조화된 파라미터 (신규) */
  bestParams?: Record<string, unknown>;
  trainScore?: number;
  validationScore?: number;
  /** 하위 호환: bestParams 문자열 */
  bestParamsStr?: string;
}

export interface WalkForwardResponseDto {
  strategyType: string;
  periods: WalkForwardPeriodDto[];
  averageValidationReturn?: number;
  averageValidationSharpe?: number;
  averageValidationMaxDrawdown?: number;
  averageValidationScore?: number;
  totalValidationTrades?: number;
}

export interface PortfolioConfigDto {
  initialCapital?: number;
  targetUniverse?: string[];
  maxPositions?: number;
  maxSymbolWeightPct?: number;
  maxSectorWeightPct?: Record<string, number>;
  rebalanceSchedule?: string;
  allocationType?: string;
  allocationParam?: number;
  maxPortfolioDrawdownPct?: number;
  feeRate?: number;
  slippageRate?: number;
}

export interface PortfolioBacktestRequestDto {
  barsBySymbol: Record<string, BarDto[]>;
  symbolToSector?: Record<string, string>;
  config?: PortfolioConfigDto;
}

export interface PortfolioBacktestResponseDto {
  equityCurve: number[];
  metrics: {
    totalReturnPct: number;
    maxDrawdownPct: number;
    sharpeRatio: number;
    totalTrades: number;
    winRatePct: number;
    totalFees: number;
  };
}

// ====== 모델 포트폴리오 (4-카테고리) ======

export interface ModelEquityHoldingDto {
  kind: 'STRATEGY' | 'SYMBOL';
  id: string;
  displayName: string;
  weightPctWithinCategory: number;
}

export interface ModelBondHoldingDto {
  symbol: string;
  displayName: string;
  yieldPct: number;
  weightPctWithinCategory: number;
}

export interface ModelAlternativeHoldingDto {
  kind: 'GOLD' | 'SILVER' | 'REAL_ESTATE' | 'COMMODITY_ETF';
  symbol?: string;
  displayName: string;
  weightPctWithinCategory: number;
  customAnnualReturnPct?: number;
}

export interface ModelCashHoldingDto {
  currency: 'KRW' | 'USD' | 'JPY' | 'CNY' | 'EUR' | 'GBP';
  displayName: string;
  annualRatePct: number;
  weightPctWithinCategory: number;
}

export interface ModelBacktestRequestDto {
  modelName: string;
  equityPct: number;
  bondPct: number;
  alternativePct: number;
  cashPct: number;
  equityHoldings: ModelEquityHoldingDto[];
  bondHoldings: ModelBondHoldingDto[];
  alternativeHoldings: ModelAlternativeHoldingDto[];
  cashHoldings: ModelCashHoldingDto[];
  rebalanceFrequency: 'NONE' | 'MONTHLY' | 'QUARTERLY' | 'SEMI_ANNUAL' | 'ANNUAL';
  initialCapital: number;
  timeframe: string;
  startDate: string;
  endDate: string;
  benchmarkSymbol?: string;
}

export interface ModelBacktestResponseDto {
  modelName: string;
  timestamps: string[];
  equityCurve: number[];
  benchmarkCurve: number[];
  allocationOverTime: Array<{
    timestamp: string;
    equityValue: number;
    bondValue: number;
    alternativeValue: number;
    pendingCashValue: number;
    cashValue: number;
  }>;
  finalAllocation: {
    equityValue: number;
    bondValue: number;
    alternativeValue: number;
    pendingCashValue: number;
    cashValue: number;
    totalValue: number;
    equityPct: number;
    bondPct: number;
    alternativePct: number;
    pendingCashPct: number;
    cashPct: number;
  };
  metrics: {
    totalReturnPct: number;
    cagrPct: number;
    maxDrawdownPct: number;
    volatilityPct: number;
    sharpeRatio: number;
    benchmarkTotalReturnPct: number;
    alphaPct: number;
  };
  rebalanceEvents: Array<{
    timestamp: string;
    totalValueBefore: number;
    description: string;
  }>;
  holdingsOverTime: Array<{
    category: 'EQUITY_STRATEGY' | 'EQUITY_SYMBOL' | 'BOND' | 'ALTERNATIVE' | 'CASH' | 'PENDING_CASH';
    holdingId: string;
    displayName: string;
    values: number[];
    marketReturnIndex: number[];
  }>;
  rebalancePeriods: Array<{
    periodIndex: number;
    startDate: string;
    endDate: string;
    startTotal: number;
    endTotal: number;
    totalReturnPct: number;
    categoryReturns: {
      equityStartValue: number;
      equityEndValue: number;
      equityReturnPct: number;
      bondStartValue: number;
      bondEndValue: number;
      bondReturnPct: number;
      alternativeStartValue: number;
      alternativeEndValue: number;
      alternativeReturnPct: number;
      cashStartValue: number;
      cashEndValue: number;
      cashReturnPct: number;
      pendingCashStartValue: number;
      pendingCashEndValue: number;
    };
  }>;
  warnings: string[];
}

// ─────────────────────────────────────────────────────────────
// 시그널 (Signals)
// ─────────────────────────────────────────────────────────────
export interface SignalDefinition {
  id: string;
  name: string;
  description?: string | null;
  valuationStrategyGroups: ValuationStrategyGroup[];
  entryRuleGroups: RuleGroupDto[];
  createdAt?: string | null;
  updatedAt?: string | null;
}

export interface SignalRequestDto {
  name: string;
  description?: string;
  valuationStrategyGroups: ValuationStrategyGroup[];
  entryRuleGroups: RuleGroupDto[];
}

export interface SignalScanRequestDto {
  signalId: string;
  /** ["NASDAQ"], ["NYSE"], 또는 빈 배열/["ALL"] = 모든 증시 */
  exchanges: string[];
  /** 선택 섹터. 빈 배열/["ALL"] = 모든 섹터 */
  sectors: string[];
  maxCandidates?: number;
}

export interface SignalScanMatch {
  ticker: string;
  companyName: string;
  exchange: string;
  sector: string;
  marketCap: number;
  lastClose: number;
  prevClose: number;
  changePct: number;
  lastDate: string;
}

export interface SignalScanResultDto {
  matches: SignalScanMatch[];
  candidateCount: number;
  scannedCount: number;
  warnings: string[];
}

// ─── 실매매 (Trading) ───────────────────────────────────────────

export interface TradingStatus {
  configured: boolean;
  env: 'mock' | 'real';
  isReal: boolean;
  tradingEnabled: boolean;
  maxOrderAmount: number;
  pendingCount: number;
}

export interface TradingHolding {
  symbol: string;
  name: string;
  quantity: number;
  avgPrice: number;
  currentPrice: number;
  evalAmount: number;
  profitLoss: number;
}

export type ProposalStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'SUBMITTED' | 'FAILED';

export interface OrderProposalDto {
  id: string;
  symbol: string;
  exchange: string;
  side: 'BUY' | 'SELL';
  quantity: number;
  limitPrice: number;
  estimatedAmount: number;
  reason: string | null;
  status: ProposalStatus;
  resultMessage: string | null;
  brokerOrderNo: string | null;
  createdAt: string;
  decidedAt: string | null;
}

export interface CreateProposalRequest {
  symbol: string;
  exchange?: string;
  side: 'BUY' | 'SELL';
  quantity: number;
  limitPrice: number;
  reason?: string;
}

export interface StrategyProposalEvaluation {
  symbol: string;
  signal: string;
  lastClose: number | null;
  lastDate: string | null;
  proposalId: string | null;
  note: string;
}

export interface StrategyProposalResult {
  proposalCount: number;
  evaluations: StrategyProposalEvaluation[];
}

export interface FromStrategyRequest {
  strategyId: string;
  symbols: string[];
  quantity: number;
  exchange?: string;
}

export interface CandleResponse {
  symbol: string;
  timeframe: string;
  dataSource: string;
  candles: Array<{ timestamp: string; open: number; high: number; low: number; close: number; volume: number }>;
}

export interface AutoTradeEntry {
  enabled: boolean;
  strategyId: string | null;
}

/**
 * "파이썬용 규칙 복사" 응답.
 *
 * 전략은 자바에서 고르고 사용자가 파이썬에 손으로 다시 만든다. 그 "다시 만든 것"이
 * 같은지 확인하려고 규칙을 기계가 읽을 수 있게 내보낸다. 사용자는 `json` 을 파이썬
 * 화면의 "자바 규칙 JSON" 칸에 붙여넣고, 파이썬이 대조해서 다르면 거부한다.
 */
export interface PythonRuleExport {
  strategyName: string;
  /** 클립보드에 넣을 문자열. 서버가 만든다 — 프론트마다 모양이 갈리면 대조가 어긋난다. */
  json: string;
  rules: { entry: unknown[]; exit: unknown[] };
  /** 파이썬에서는 규칙이 아니라 티커 설정인 것들. JSON 에 넣으면 저쪽이 거부한다. */
  protectiveExits: ProtectiveExit[];
  notes: string[];
}

/** 파이썬에서 규칙이 아니라 **티커 설정**인 청산. 사용자가 저쪽 화면에 옮겨 적어야 한다. */
export interface ProtectiveExit {
  javaRule: string;
  pythonSetting: string;
  value: number;
  note?: string | null;
}

// ─────────────────────────────────────────────────────────────────
// 집행 (파이썬 집행기 연동)
//
// 전략 탐색·검증은 여기(자바), 주문 집행은 파이썬이 한다. 호출은 한 방향이며
// 브라우저는 집행기를 직접 부르지 않는다 (자바가 서버에서 대신 부른다).
// ─────────────────────────────────────────────────────────────────

/** 집행기 생존 확인. 꺼져 있어도 오류가 아니라 `reachable: false` 다. */
export interface ExecutorHealth {
  reachable: boolean;
  enabled: boolean;
  url?: string;
  message?: string;
  status?: {
    executor: string;
    gates: {
      kis_env: string;
      live_trading_enabled: boolean;
      /** 둘 다 참일 때만 실전이다. 화면이 가장 크게 보여야 하는 값. */
      is_live: boolean;
      kill_switch_present: boolean;
    };
    running: boolean;
    crashed: boolean;
    group?: string | null;
    /** ★ 재시작 횟수. 조용히 되살아나면 "4주간 크래시 0회" 를 확인할 수 없다. */
    restarts: number;
    give_up_reason?: string;
    now: string;
  };
}

export interface ExecutorSession {
  running: boolean;
  crashed: boolean;
  session: Record<string, unknown> | null;
  kill_switch_present: boolean;
  lock_present: boolean;
}

/**
 * 전송 요청. **성적이 여기 없다** — 자바 서버가 백테스트를 직접 다시 돌려서 만든다.
 * 화면이 준 숫자를 그대로 실으면 개발자 도구로 고친 값도 "자바 검증됨"이 된다.
 */
export interface ExecutionPushRequest {
  strategyId: string;
  symbol: string;
  interval: string;
  startDate: string;
  endDate: string;
  presetName?: string;
  note?: string;
}

// ─────────────────────────────────────────────────────────────────
// AI 데스크
//
// 결재선: 리서치(AI) → 리스크(AI) → PM(AI) → ★CIO(사람) → 집행기.
// 에이전트는 PM_APPROVED 까지만 만들 수 있다 — 그 위는 서버가 사람에게만 허용한다.
// ─────────────────────────────────────────────────────────────────

export interface DeskStatus {
  enabled: boolean;
  hasApiKey: boolean;
  usable: boolean;
  model: string;
  message: string;
}

export type IdeaStage =
  | 'DRAFT'
  | 'RISK_REVIEWED'
  | 'PM_APPROVED'
  | 'CIO_APPROVED'
  | 'LIVE'
  | 'REJECTED';

export type DeskActor = 'RESEARCH' | 'RISK' | 'PM' | 'CIO';

/** 한 팀이 남긴 검토 기록. concerns 가 비어 있으면 검토하지 않은 것으로 본다. */
export interface DeskMemo {
  actor: DeskActor;
  verdict: 'ADVANCE' | 'REJECT' | 'HOLD';
  summary: string;
  /** 주장 전문. 화면이 반드시 보여야 하는 것 — 결론만 보고 결재하면 안 된다. */
  body: string;
  concerns: string[];
  createdAt: string;
}

export interface InvestmentIdea {
  id: string;
  title: string;
  symbol: string;
  thesis: string;
  timeframe: string;
  entryRules: Array<{ indicator: string; params: Record<string, unknown>; condition?: string | null; value?: number | null }>;
  exitRules: Array<{ indicator: string; params: Record<string, unknown>; condition?: string | null; value?: number | null }>;
  targetWeightPct: number;
  horizonDays: number;
  stopLossPct: number;
  takeProfitPct: number;
  stage: IdeaStage;
  memos: DeskMemo[];
  presetName: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface ExecutionPushResult {
  preset: string;
  /** 집행기 응답 그대로. `rules_matched` 가 false 면 규칙 대조가 안 된 것이다. */
  executor: {
    validated?: boolean;
    source?: string;
    rules_matched?: boolean;
    created?: boolean;
    [key: string]: unknown;
  };
  /** ★ 아직 사람이 해야 하는 일. 손절·익절은 집행기에서 티커 설정이라 넘어가지 않는다. */
  protectiveExits: ProtectiveExit[];
  notes: string[];
  metrics: {
    totalReturnPct: number;
    /** 음수다. 자바 화면의 양수 크기와 부호가 반대인 것이 정상이다. */
    maxDrawdownPct: number;
    winRatePct: number;
    sharpeRatio: number;
    bars: number;
    fills: number;
  };
}
