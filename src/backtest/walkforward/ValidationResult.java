package backtest.walkforward;

import backtest.engine.PerformanceMetrics;

/**
 * 검증 구간 성과.
 * 학습 구간에서 선택된 파라미터로 검증 구간 백테스트 결과.
 */
public record ValidationResult(
        ParameterSet paramsUsed,
        PerformanceMetrics validationMetrics,
        Double validationScore,
        int periodIndex
) {
    public static ValidationResult of(ParameterSet paramsUsed, PerformanceMetrics validationMetrics,
                                     Double validationScore, int periodIndex) {
        return new ValidationResult(paramsUsed, validationMetrics, validationScore, periodIndex);
    }
}
