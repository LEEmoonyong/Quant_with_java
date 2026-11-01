package backtest.api.dto;

/**
 * 전략별 성과 요약 DTO.
 */
public record StrategyResultDto(
        String strategyName,
        double totalReturn,
        double winRate,
        double maxDrawdown,
        double sharpeRatio,
        int tradeCount
) {
}
