package backtest.service;

import backtest.engine.BacktestResult;

/**
 * 전략 비교 결과 (전략명 + 전체 백테스트 결과).
 * Compare API가 equityCurve, extendedMetrics, trades를 반환하기 위해 사용.
 */
public record CompareResult(String strategyName, BacktestResult result) {
    public StrategyResult toStrategyResult() {
        return StrategyResult.from(strategyName, result);
    }
}
