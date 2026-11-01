package backtest.engine.report;

import backtest.engine.PerformanceMetrics;

import java.util.Optional;

/**
 * 기관형 성과 리포트.
 * InstitutionalMetrics + 월별/연별 분해 + 벤치마크 대비.
 */
public record PerformanceReport(
        InstitutionalMetrics metrics,
        ReturnBreakdown returnBreakdown,
        BenchmarkMetrics benchmarkMetrics
) {
    public PerformanceMetrics coreMetrics() {
        return metrics.core();
    }

    public Optional<BenchmarkMetrics> benchmark() {
        return Optional.ofNullable(benchmarkMetrics);
    }
}
