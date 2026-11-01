package backtest.walkforward;

import backtest.engine.PerformanceMetrics;

import java.util.Collections;
import java.util.List;

/**
 * Walk-Forward 검증 구간별 성과 요약 리포트.
 */
public record WalkForwardReport(
        String strategyType,
        WalkForwardConfig config,
        List<OptimizationResult> optimizationResults,
        List<ValidationResult> validationResults
) {
    public WalkForwardReport {
        optimizationResults = optimizationResults != null ? List.copyOf(optimizationResults) : List.of();
        validationResults = validationResults != null ? List.copyOf(validationResults) : List.of();
    }

    public int periodCount() {
        return validationResults.size();
    }

    /**
     * 검증 구간 전체 평균 수익률.
     */
    public double averageValidationReturn() {
        if (validationResults.isEmpty()) return 0;
        return validationResults.stream()
                .filter(r -> r.validationMetrics() != null)
                .mapToDouble(r -> r.validationMetrics().totalReturnPct())
                .average()
                .orElse(0);
    }

    /**
     * 검증 구간 전체 평균 샤프 비율.
     */
    public double averageValidationSharpe() {
        if (validationResults.isEmpty()) return 0;
        return validationResults.stream()
                .filter(r -> r.validationMetrics() != null)
                .mapToDouble(r -> r.validationMetrics().sharpeRatio())
                .average()
                .orElse(0);
    }

    /**
     * 검증 구간 전체 평균 MDD.
     */
    public double averageValidationMaxDrawdown() {
        if (validationResults.isEmpty()) return 0;
        return validationResults.stream()
                .filter(r -> r.validationMetrics() != null)
                .mapToDouble(r -> r.validationMetrics().maxDrawdownPct())
                .average()
                .orElse(0);
    }

    /**
     * 검증 구간 총 거래 수.
     */
    public int totalValidationTrades() {
        return validationResults.stream()
                .filter(r -> r.validationMetrics() != null)
                .mapToInt(r -> r.validationMetrics().totalTrades())
                .sum();
    }

    /** 검증 구간 평균 composite score (OOS). */
    public double averageValidationScore() {
        return validationResults.stream()
                .filter(r -> r.validationScore() != null)
                .mapToDouble(ValidationResult::validationScore)
                .average()
                .orElse(0);
    }

    /**
     * 학습 구간 평균 수익률 (참고용).
     */
    public double averageTrainReturn() {
        if (optimizationResults.isEmpty()) return 0;
        return optimizationResults.stream()
                .mapToDouble(r -> r.trainMetrics().totalReturnPct())
                .average()
                .orElse(0);
    }
}
