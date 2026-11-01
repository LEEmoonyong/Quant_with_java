package backtest.api.dto;

import java.util.List;

/**
 * 포트폴리오 백테스트 응답.
 */
public record PortfolioBacktestResponseDto(
        List<Double> equityCurve,
        PortfolioMetricsDto metrics
) {
    public record PortfolioMetricsDto(
            double totalReturnPct,
            double maxDrawdownPct,
            double sharpeRatio,
            int totalTrades,
            double winRatePct,
            double totalFees
    ) {}
}
