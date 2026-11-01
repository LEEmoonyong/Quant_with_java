package backtest.portfolio.allocation;

/**
 * 배분 컨텍스트.
 */
public record AllocationContext(
        double totalEquity,
        double availableCash,
        int currentPositionCount,
        int maxPositions,
        double atr,
        double riskPerTrade
) {
}
