package backtest.api.dto;

/**
 * 성과 요약 (최적화/WalkForward용).
 */
public record MetricsSummaryDto(
        double totalReturnPct,
        double maxDrawdownPct,
        double sharpeRatio,
        double profitFactor,
        int totalTrades
) {
}
