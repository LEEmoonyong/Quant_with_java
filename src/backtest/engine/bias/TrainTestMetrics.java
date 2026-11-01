package backtest.engine.bias;

import backtest.engine.PerformanceMetrics;

/**
 * Train/Test 구간별 성과. Overfitting 검증용.
 */
public record TrainTestMetrics(
        PerformanceMetrics train,
        PerformanceMetrics test
) {
}
