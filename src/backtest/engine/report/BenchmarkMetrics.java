package backtest.engine.report;

/**
 * 벤치마크 대비 성과 지표.
 */
public record BenchmarkMetrics(
        double alpha,
        double beta,
        double informationRatio
) {}
