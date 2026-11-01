package backtest.api.dto;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * POST /api/backtest 응답 DTO.
 * candleSeries: 차트용 캔들. tradeMarkers: 진입/청산 마커.
 * tradeLogs: 상세 거래 로그(exitReason, MFE/MAE). diagnostics: 체결/충돌 정책 등.
 */
public record BacktestResponseDto(
        String strategyName,
        double totalReturn,
        double winRate,
        double maxDrawdown,
        double sharpeRatio,
        int tradeCount,
        List<Double> equityCurve,
        ExtendedMetricsDto extendedMetrics,
        List<TradeDto> trades,
        AppliedOptions appliedOptions,
        ValidationSummaryDto validationSummary,
        RiskSummaryDto riskSummary,
        RegimeSummaryDto regimeSummary,
        DebugSummaryDto debugSummary,
        MarketContextDto marketContext,
        List<CandleDto> candleSeries,
        List<TradeMarkerDto> tradeMarkers,
        List<TradeLogDto> tradeLogs,
        List<EquityPointDto> equityCurvePoints,
        List<DrawdownPointDto> drawdownCurve,
        BacktestDiagnosticsDto diagnostics,
        Integer warmupBars,
        String dataRangeActual,
        List<String> usedResolvedSymbols,
        VirtualEtfSummaryDto virtualEtfSummary
) {
    public BacktestResponseDto(String strategyName, double totalReturn, double winRate,
                               double maxDrawdown, double sharpeRatio, int tradeCount,
                               List<Double> equityCurve) {
        this(strategyName, totalReturn, winRate, maxDrawdown, sharpeRatio, tradeCount, equityCurve, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
    }

    public BacktestResponseDto(String strategyName, double totalReturn, double winRate,
                               double maxDrawdown, double sharpeRatio, int tradeCount,
                               List<Double> equityCurve, ExtendedMetricsDto extendedMetrics) {
        this(strategyName, totalReturn, winRate, maxDrawdown, sharpeRatio, tradeCount, equityCurve, extendedMetrics, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
    }

    public BacktestResponseDto(String strategyName, double totalReturn, double winRate,
                               double maxDrawdown, double sharpeRatio, int tradeCount,
                               List<Double> equityCurve, ExtendedMetricsDto extendedMetrics, List<TradeDto> trades) {
        this(strategyName, totalReturn, winRate, maxDrawdown, sharpeRatio, tradeCount, equityCurve, extendedMetrics, trades, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
    }

    public BacktestResponseDto {
        trades = trades != null ? List.copyOf(trades) : Collections.emptyList();
        candleSeries = candleSeries != null ? List.copyOf(candleSeries) : Collections.emptyList();
        tradeMarkers = tradeMarkers != null ? List.copyOf(tradeMarkers) : Collections.emptyList();
        tradeLogs = tradeLogs != null ? List.copyOf(tradeLogs) : Collections.emptyList();
        equityCurvePoints = equityCurvePoints != null ? List.copyOf(equityCurvePoints) : Collections.emptyList();
        drawdownCurve = drawdownCurve != null ? List.copyOf(drawdownCurve) : Collections.emptyList();
        usedResolvedSymbols = usedResolvedSymbols != null ? List.copyOf(usedResolvedSymbols) : Collections.emptyList();
    }

    /** Virtual ETF 백테스트 시 결과 요약 (sector/industry, cap group, 구성 종목). */
    public record VirtualEtfSummaryDto(
            String sector,
            String industry,
            String marketCapGroup,
            List<String> constituents,
            String displayName,
            double basePrice,
            String weighting,
            String sourceType,
            int constituentCount,
            /**
             * Virtual ETF 구성 종목을 결정한 기준일(as-of date).
             * - 수정 전: 현재 시점 기준 구성으로 고정되어 과거 백테스트에서 survivorship bias 유발 가능
             * - 수정 후: 백테스트 startDate를 asOfDate로 전달하고, 해당 기준일을 응답에도 포함해 디버깅/검증 가능하게 한다.
             */
            String asOfDate,
            String selectionSummary,
            List<VirtualEtfPreviewDto.SelectionBreakdown> selectionBreakdown
    ) {
        public VirtualEtfSummaryDto {
            constituents = constituents != null ? List.copyOf(constituents) : List.of();
            selectionBreakdown = selectionBreakdown != null ? List.copyOf(selectionBreakdown) : List.of();
        }
    }

    public record MarketContextDto(
            String symbol,
            String timeframe,
            String startDate,
            String endDate,
            int loadedBarCount,
            String dataSource,
            String resampledFromTf,
            String actualLoadedStart,
            String actualLoadedEnd,
            String priceMode,
            Double lastCandleClose
    ) {
        public MarketContextDto(String symbol, String timeframe, String startDate, String endDate,
                               int loadedBarCount, String dataSource, String resampledFromTf) {
            this(symbol, timeframe, startDate, endDate, loadedBarCount, dataSource, resampledFromTf, null, null, null, null);
        }

        public MarketContextDto(String symbol, String timeframe, String startDate, String endDate,
                               int loadedBarCount, String dataSource) {
            this(symbol, timeframe, startDate, endDate, loadedBarCount, dataSource, null, null, null, null, null);
        }
    }

    public record ExtendedMetricsDto(
            double cagrPct,
            double sortinoRatio,
            double calmarRatio,
            double expectancy,
            double averageWin,
            double averageLoss,
            double averageWinPct,
            double averageLossPct,
            double payoffRatio,
            double recoveryFactor,
            double exposurePct,
            double avgHoldingPeriodDays,
            Map<String, Double> monthlyReturns,
            Map<Integer, Double> yearlyReturns
    ) {}
}
