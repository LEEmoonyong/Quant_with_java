package backtest.engine.report;

import backtest.engine.Bar;
import backtest.engine.BacktestResult;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 벤치마크 대비 성과 분석기.
 * strategy vs benchmark equity curve 비교, Alpha/Beta, Excess Return, Tracking Error,
 * Information Ratio, MDD 비교, 차트용 데이터 생성.
 */
public final class BenchmarkAnalyzer {

    private static final int TRADING_DAYS_PER_YEAR = 252;

    /**
     * 전략 equity curve + 벤치마크 equity curve로 분석.
     * strategyEquity.length = benchmarkEquity.length = bars.size() + 1
     */
    public static ComparativePerformanceReport analyze(
            List<Double> strategyEquityCurve,
            List<Double> benchmarkEquityCurve,
            List<Bar> bars
    ) {
        if (strategyEquityCurve == null || strategyEquityCurve.size() < 2) {
            throw new IllegalArgumentException("전략 자산 곡선이 비어있거나 너무 짧습니다.");
        }
        if (benchmarkEquityCurve == null || benchmarkEquityCurve.size() < 2) {
            throw new IllegalArgumentException("벤치마크 자산 곡선이 비어있거나 너무 짧습니다.");
        }

        int n = Math.min(strategyEquityCurve.size() - 1, benchmarkEquityCurve.size() - 1);
        List<Double> stratRet = periodReturns(strategyEquityCurve, n);
        List<Double> benchRet = periodReturns(benchmarkEquityCurve, n);

        return buildReport(
                trimEquity(strategyEquityCurve, n + 1),
                trimEquity(benchmarkEquityCurve, n + 1),
                stratRet, benchRet, bars, n
        );
    }

    /**
     * 전략 equity curve + 벤치마크 period returns로 분석.
     * 벤치마크 equity는 initialCapital로부터 수익률 누적하여 생성.
     */
    public static ComparativePerformanceReport analyze(
            List<Double> strategyEquityCurve,
            List<Double> benchmarkPeriodReturns,
            double initialCapital,
            List<Bar> bars
    ) {
        if (strategyEquityCurve == null || strategyEquityCurve.size() < 2) {
            throw new IllegalArgumentException("전략 자산 곡선이 비어있거나 너무 짧습니다.");
        }
        if (benchmarkPeriodReturns == null || benchmarkPeriodReturns.isEmpty()) {
            throw new IllegalArgumentException("벤치마크 수익률이 비어있습니다.");
        }

        List<Double> benchmarkEquity = buildEquityFromReturns(initialCapital, benchmarkPeriodReturns);
        int n = Math.min(Math.min(strategyEquityCurve.size() - 1, benchmarkEquity.size() - 1), benchmarkPeriodReturns.size());
        List<Double> stratRet = periodReturns(strategyEquityCurve, n);
        List<Double> benchRet = periodReturns(benchmarkEquity, n);

        return buildReport(
                trimEquity(strategyEquityCurve, n + 1),
                trimEquity(benchmarkEquity, n + 1),
                stratRet, benchRet, bars, n
        );
    }

    /**
     * BacktestResult + 벤치마크 equity curve로 분석.
     */
    public static ComparativePerformanceReport analyze(BacktestResult result, List<Double> benchmarkEquityCurve) {
        List<Bar> bars = result.barsOpt().orElse(List.of());
        return analyze(result.equityCurve(), benchmarkEquityCurve, bars);
    }

    /**
     * BacktestResult + 벤치마크 period returns로 분석.
     */
    public static ComparativePerformanceReport analyzeWithPeriodReturns(BacktestResult result, List<Double> benchmarkPeriodReturns) {
        List<Bar> bars = result.barsOpt().orElse(List.of());
        return analyze(result.equityCurve(), benchmarkPeriodReturns,
                result.config().initialCapital(), bars);
    }

    private static ComparativePerformanceReport buildReport(
            List<Double> stratEquity,
            List<Double> benchEquity,
            List<Double> stratRet,
            List<Double> benchRet,
            List<Bar> bars,
            int periodCount
    ) {
        double initStrat = stratEquity.get(0);
        double initBench = benchEquity.get(0);

        List<Double> excessRet = new ArrayList<>();
        for (int i = 0; i < stratRet.size() && i < benchRet.size(); i++) {
            excessRet.add(stratRet.get(i) - benchRet.get(i));
        }

        double excessReturnPct = initStrat > 0 && initBench > 0
                ? (stratEquity.get(stratEquity.size() - 1) / initStrat - benchEquity.get(benchEquity.size() - 1) / initBench) * 100
                : 0;

        double alphaPct = 0;
        double beta = 0;
        double trackingErrorPct = 0;
        double informationRatio = 0;

        if (stratRet.size() >= 2 && benchRet.size() >= 2) {
            int n = Math.min(stratRet.size(), benchRet.size());
            double sMean = stratRet.subList(0, n).stream().mapToDouble(d -> d).average().orElse(0);
            double bMean = benchRet.subList(0, n).stream().mapToDouble(d -> d).average().orElse(0);

            double bVar = 0;
            double cov = 0;
            for (int i = 0; i < n; i++) {
                double bd = benchRet.get(i) - bMean;
                double sd = stratRet.get(i) - sMean;
                bVar += bd * bd;
                cov += sd * bd;
            }
            bVar /= n;
            cov /= n;
            beta = bVar > 0 ? cov / bVar : 0;

            double sAnnRet = sMean * TRADING_DAYS_PER_YEAR;
            double bAnnRet = bMean * TRADING_DAYS_PER_YEAR;
            alphaPct = (sAnnRet - beta * bAnnRet) * 100;

            double teVar = 0;
            for (int i = 0; i < n; i++) {
                double diff = stratRet.get(i) - benchRet.get(i);
                teVar += diff * diff;
            }
            double te = n > 0 ? Math.sqrt(teVar / n) * Math.sqrt(TRADING_DAYS_PER_YEAR) : 0;
            trackingErrorPct = te * 100;
            informationRatio = te > 0 ? (sAnnRet - bAnnRet) / te : 0;
        }

        double stratMdd = maxDrawdown(stratEquity);
        double benchMdd = maxDrawdown(benchEquity);

        ComparativeMetrics metrics = new ComparativeMetrics(
                alphaPct, beta, excessReturnPct, trackingErrorPct, informationRatio,
                stratMdd, benchMdd
        );

        List<ChartDataPoint> chartData = buildChartData(stratEquity, benchEquity, initStrat, initBench, bars);

        return new ComparativePerformanceReport(
                stratEquity, benchEquity, stratRet, benchRet, excessRet, metrics, chartData
        );
    }

    private static List<ChartDataPoint> buildChartData(List<Double> stratEquity, List<Double> benchEquity,
                                                       double initStrat, double initBench, List<Bar> bars) {
        List<ChartDataPoint> data = new ArrayList<>();
        double stratPeak = stratEquity.get(0);
        double benchPeak = benchEquity.get(0);

        for (int i = 0; i < stratEquity.size() && i < benchEquity.size(); i++) {
            double se = stratEquity.get(i);
            double be = benchEquity.get(i);
            if (se > stratPeak) stratPeak = se;
            if (be > benchPeak) benchPeak = be;

            double stratCumPct = initStrat > 0 ? ((se - initStrat) / initStrat) * 100 : 0;
            double benchCumPct = initBench > 0 ? ((be - initBench) / initBench) * 100 : 0;
            double stratDd = stratPeak > 0 ? ((stratPeak - se) / stratPeak) * 100 : 0;
            double benchDd = benchPeak > 0 ? ((benchPeak - be) / benchPeak) * 100 : 0;

            LocalDateTime ts = LocalDateTime.MIN;
            if (bars != null && !bars.isEmpty()) {
                int idx = i > 0 ? Math.min(i - 1, bars.size() - 1) : 0;
                ts = bars.get(idx).timestamp();
            }

            data.add(new ChartDataPoint(ts, stratCumPct, benchCumPct, stratDd, benchDd));
        }

        return data;
    }

    private static List<Double> periodReturns(List<Double> equity, int count) {
        List<Double> ret = new ArrayList<>();
        for (int i = 1; i < equity.size() && ret.size() < count; i++) {
            double prev = equity.get(i - 1);
            if (prev > 0) {
                ret.add((equity.get(i) - prev) / prev);
            }
        }
        return ret;
    }

    private static List<Double> trimEquity(List<Double> equity, int size) {
        if (equity.size() <= size) return List.copyOf(equity);
        return equity.subList(0, size);
    }

    private static List<Double> buildEquityFromReturns(double initial, List<Double> returns) {
        List<Double> eq = new ArrayList<>();
        eq.add(initial);
        double v = initial;
        for (double r : returns) {
            v *= (1 + r);
            eq.add(v);
        }
        return eq;
    }

    private static double maxDrawdown(List<Double> equity) {
        if (equity == null || equity.size() < 2) return 0;
        double peak = equity.get(0);
        double mdd = 0;
        for (double e : equity) {
            if (e > peak) peak = e;
            double dd = peak > 0 ? ((peak - e) / peak) * 100 : 0;
            if (dd > mdd) mdd = dd;
        }
        return mdd;
    }
}
