package backtest.api.dto;

import java.util.List;

/**
 * 벤치마크 분석 응답.
 */
public record BenchmarkAnalyzeResponseDto(
        List<Double> strategyEquityCurve,
        List<Double> benchmarkEquityCurve,
        List<Double> strategyPeriodReturns,
        List<Double> benchmarkPeriodReturns,
        List<Double> excessReturns,
        ComparativeMetricsDto metrics,
        List<ChartDataPointDto> chartData
) {
    public record ComparativeMetricsDto(
            double alphaPct,
            double beta,
            double excessReturnPct,
            double trackingErrorPct,
            double informationRatio,
            double strategyMaxDrawdownPct,
            double benchmarkMaxDrawdownPct
    ) {}

    public record ChartDataPointDto(
            String timestamp,
            double strategyCumulativeReturnPct,
            double benchmarkCumulativeReturnPct,
            double strategyDrawdownPct,
            double benchmarkDrawdownPct
    ) {}
}
