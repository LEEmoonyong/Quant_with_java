package backtest.walkforward;

import backtest.engine.PerformanceMetrics;

/**
 * 학습 구간 최적화 결과.
 * 파라미터 그리드 탐색 후 목표 지표가 최대인 파라미터와 성과.
 */
public record OptimizationResult(
        ParameterSet bestParams,
        PerformanceMetrics trainMetrics,
        double objectiveValue,
        int periodIndex
) {
}
