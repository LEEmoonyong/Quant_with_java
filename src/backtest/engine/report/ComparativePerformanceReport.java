package backtest.engine.report;

import backtest.engine.Bar;

import java.util.List;

/**
 * 전략 vs 벤치마크 비교 성과 리포트.
 * equity curve 비교, Alpha/Beta, Excess Return, Tracking Error, IR, MDD 비교, 차트 데이터.
 */
public record ComparativePerformanceReport(
        List<Double> strategyEquityCurve,
        List<Double> benchmarkEquityCurve,
        List<Double> strategyPeriodReturns,
        List<Double> benchmarkPeriodReturns,
        List<Double> excessReturns,
        ComparativeMetrics metrics,
        List<ChartDataPoint> chartData
) {
    public double strategyTotalReturnPct() {
        if (strategyEquityCurve == null || strategyEquityCurve.size() < 2) return 0;
        double init = strategyEquityCurve.get(0);
        double fin = strategyEquityCurve.get(strategyEquityCurve.size() - 1);
        return init > 0 ? ((fin - init) / init) * 100 : 0;
    }

    public double benchmarkTotalReturnPct() {
        if (benchmarkEquityCurve == null || benchmarkEquityCurve.size() < 2) return 0;
        double init = benchmarkEquityCurve.get(0);
        double fin = benchmarkEquityCurve.get(benchmarkEquityCurve.size() - 1);
        return init > 0 ? ((fin - init) / init) * 100 : 0;
    }
}
