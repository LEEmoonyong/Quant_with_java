package backtest.engine.report;

/**
 * 벤치마크 대비 성과 지표.
 */
public record ComparativeMetrics(
        double alphaPct,
        double beta,
        double excessReturnPct,
        double trackingErrorPct,
        double informationRatio,
        double strategyMaxDrawdownPct,
        double benchmarkMaxDrawdownPct
) {}
