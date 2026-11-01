package backtest.optimization;

import backtest.engine.PerformanceMetrics;
import backtest.walkforward.ParameterSet;

/**
 * 단일 파라미터 조합의 최적화 실행 결과.
 */
public record OptimizationRun(
        ParameterSet params,
        PerformanceMetrics inSampleMetrics,
        PerformanceMetrics outOfSampleMetrics,
        double inSampleScore,
        Double outOfSampleScore
) {
    /** OOS 검증 없이 In-Sample만 사용 */
    public static OptimizationRun inSampleOnly(ParameterSet params,
                                               PerformanceMetrics inSampleMetrics,
                                               double inSampleScore) {
        return new OptimizationRun(params, inSampleMetrics, null, inSampleScore, null);
    }

    /** In-Sample + Out-of-Sample 검증 */
    public static OptimizationRun withOOS(ParameterSet params,
                                          PerformanceMetrics inSampleMetrics,
                                          PerformanceMetrics outOfSampleMetrics,
                                          double inSampleScore,
                                          double outOfSampleScore) {
        return new OptimizationRun(params, inSampleMetrics, outOfSampleMetrics,
                inSampleScore, outOfSampleScore);
    }

    public boolean hasOutOfSample() {
        return outOfSampleMetrics != null && outOfSampleScore != null;
    }
}
