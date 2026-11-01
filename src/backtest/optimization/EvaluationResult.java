package backtest.optimization;

import backtest.engine.PerformanceMetrics;
import backtest.walkforward.ParameterSet;

/**
 * 단일 파라미터 조합 평가 결과.
 * 성공 시 metrics/score, 실패 시 error 메시지.
 */
public record EvaluationResult(
        ParameterSet params,
        PerformanceMetrics trainMetrics,
        PerformanceMetrics testMetrics,
        double trainScore,
        Double testScore,
        String error
) {
    public boolean isSuccess() {
        return error == null;
    }

    public static EvaluationResult success(ParameterSet params,
                                          PerformanceMetrics trainMetrics,
                                          PerformanceMetrics testMetrics,
                                          double trainScore,
                                          Double testScore) {
        return new EvaluationResult(params, trainMetrics, testMetrics, trainScore, testScore, null);
    }

    public static EvaluationResult failure(ParameterSet params, String error) {
        return new EvaluationResult(params, null, null, Double.NaN, null, error);
    }
}
