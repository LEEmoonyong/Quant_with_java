package backtest.service;

/**
 * 전략별 백테스트 성과 요약.
 * 전략 비교 시 사용한다.
 */
public record StrategyResult(
        String strategyName,
        double totalReturn,
        double winRate,
        double maxDrawdown,
        double sharpeRatio,
        int tradeCount
) {
    /**
     * BacktestResult와 전략 이름으로부터 StrategyResult 생성.
     */
    public static StrategyResult from(String strategyName, backtest.engine.BacktestResult result) {
        var m = result.metrics();
        return new StrategyResult(
                strategyName,
                m.totalReturnPct(),
                m.winRatePct(),
                m.maxDrawdownPct(),
                m.sharpeRatio(),
                m.totalTrades()
        );
    }
}
