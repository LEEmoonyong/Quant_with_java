package backtest.engine.report;

import backtest.engine.*;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.*;
import java.util.function.Predicate;

/**
 * 기관형 성과 지표 계산기.
 * trades, equityCurve, bars로부터 InstitutionalMetrics, ReturnBreakdown, BenchmarkMetrics 생성.
 */
public final class MetricsCalculator {

    private static final int TRADING_DAYS_PER_YEAR = 252;

    /**
     * 전체 리포트 계산. bars는 백테스트에 사용된 구간과 동일해야 함.
     * equityCurve.length = bars.size() + 1
     *
     * @param benchmarkReturns null 가능. 일수익률 리스트, bars 수와 동일.
     */
    public static PerformanceReport compute(
            List<Trade> trades,
            List<Double> equityCurve,
            List<Bar> bars,
            double initialCapital,
            List<Double> benchmarkReturns
    ) {
        if (equityCurve == null || equityCurve.isEmpty()) {
            throw new IllegalArgumentException("자산 곡선이 비어있습니다.");
        }

        PerformanceMetrics core = PerformanceMetrics.from(trades, equityCurve, initialCapital, bars);
        double turnover = calculateTurnover(trades, equityCurve);

        InstitutionalMetrics inst = new InstitutionalMetrics(
                core,
                core.cagrPct(), core.calmarRatio(), core.sortinoRatio(), core.expectancy(),
                core.averageWin(), core.averageLoss(), core.payoffRatio(), core.recoveryFactor(),
                core.exposurePct(), core.avgHoldingPeriodDays(), turnover
        );

        ReturnBreakdown breakdown = core.monthlyReturns().isEmpty() && core.yearlyReturns().isEmpty()
                ? computeReturnBreakdown(equityCurve, bars, initialCapital)
                : new ReturnBreakdown(core.monthlyReturns(), core.yearlyReturns());

        BenchmarkMetrics bench = null;
        if (benchmarkReturns != null && benchmarkReturns.size() >= 2
                && benchmarkReturns.size() >= equityCurve.size() - 1) {
            List<Double> strategyReturns = periodReturns(equityCurve);
            int n = Math.min(strategyReturns.size(), benchmarkReturns.size());
            bench = computeBenchmarkMetrics(
                    strategyReturns.subList(0, n),
                    benchmarkReturns.subList(0, n)
            );
        }

        return new PerformanceReport(inst, breakdown, bench);
    }

    /**
     * 벤치마크 없이 계산.
     */
    public static PerformanceReport compute(List<Trade> trades, List<Double> equityCurve,
                                            List<Bar> bars, double initialCapital) {
        return compute(trades, equityCurve, bars, initialCapital, null);
    }

    /**
     * BacktestResult로 계산. result.bars()가 있으면 사용, 없으면 bars 파라미터 필요.
     */
    public static PerformanceReport fromResult(BacktestResult result) {
        return fromResult(result, null, null);
    }

    public static PerformanceReport fromResult(BacktestResult result, List<Bar> bars) {
        return fromResult(result, bars, null);
    }

    public static PerformanceReport fromResult(BacktestResult result, List<Bar> bars,
                                              List<Double> benchmarkReturns) {
        List<Bar> b = result.barsOpt().orElse(bars);
        if (b == null || b.isEmpty()) {
            return compute(result.trades(), result.equityCurve(), List.of(),
                    result.config().initialCapital(), benchmarkReturns);
        }
        return compute(result.trades(), result.equityCurve(), b,
                result.config().initialCapital(), benchmarkReturns);
    }

    private static double calculateTurnover(List<Trade> trades, List<Double> equityCurve) {
        if (equityCurve == null || equityCurve.isEmpty() || trades == null || trades.isEmpty()) return 0;
        double totalTraded = trades.stream()
                .mapToDouble(t -> t.quantity() * (t.entryOrder().executedPrice() + t.exitOrder().executedPrice()))
                .sum();
        double avgEquity = equityCurve.stream().mapToDouble(d -> d).average().orElse(1);
        return avgEquity > 0 ? totalTraded / avgEquity : 0;
    }

    private static List<Double> periodReturns(List<Double> equityCurve) {
        List<Double> ret = new ArrayList<>();
        for (int i = 1; i < equityCurve.size(); i++) {
            double prev = equityCurve.get(i - 1);
            if (prev > 0) {
                ret.add((equityCurve.get(i) - prev) / prev);
            }
        }
        return ret;
    }

    private static ReturnBreakdown computeReturnBreakdown(List<Double> equityCurve,
                                                          List<Bar> bars,
                                                          double initialCapital) {
        if (bars == null || bars.size() < 1 || equityCurve.size() < 2 || equityCurve.size() != bars.size() + 1) {
            return ReturnBreakdown.empty();
        }

        // bars[i] → return = (equityCurve[i+1] - equityCurve[i]) / equityCurve[i]
        Map<YearMonth, List<Double>> monthlyR = new LinkedHashMap<>();
        Map<Integer, List<Double>> yearlyR = new LinkedHashMap<>();
        for (int i = 0; i < bars.size() && i + 1 < equityCurve.size(); i++) {
            double prev = equityCurve.get(i);
            if (prev <= 0) continue;
            double ret = (equityCurve.get(i + 1) - prev) / prev;
            YearMonth ym = YearMonth.from(bars.get(i).timestamp());
            int y = bars.get(i).timestamp().getYear();
            monthlyR.computeIfAbsent(ym, k -> new ArrayList<>()).add(ret);
            yearlyR.computeIfAbsent(y, k -> new ArrayList<>()).add(ret);
        }

        Map<String, Double> monthlyReturns = new LinkedHashMap<>();
        for (Map.Entry<YearMonth, List<Double>> e : monthlyR.entrySet()) {
            double compound = 1.0;
            for (double r : e.getValue()) compound *= (1 + r);
            monthlyReturns.put(e.getKey().toString(), (compound - 1) * 100);
        }

        Map<Integer, Double> yearlyReturns = new LinkedHashMap<>();
        for (Map.Entry<Integer, List<Double>> e : yearlyR.entrySet()) {
            double compound = 1.0;
            for (double r : e.getValue()) compound *= (1 + r);
            yearlyReturns.put(e.getKey(), (compound - 1) * 100);
        }

        return new ReturnBreakdown(monthlyReturns, yearlyReturns);
    }

    private static BenchmarkMetrics computeBenchmarkMetrics(List<Double> strategyReturns,
                                                            List<Double> benchmarkReturns) {
        int n = strategyReturns.size();
        if (n < 2) return new BenchmarkMetrics(0, 0, 0);

        double sMean = strategyReturns.stream().mapToDouble(d -> d).average().orElse(0);
        double bMean = benchmarkReturns.stream().mapToDouble(d -> d).average().orElse(0);

        double bVar = 0, cov = 0;
        for (int i = 0; i < n; i++) {
            double bd = benchmarkReturns.get(i) - bMean;
            double sd = strategyReturns.get(i) - sMean;
            bVar += bd * bd;
            cov += sd * bd;
        }
        bVar /= n;
        cov /= n;
        double beta = bVar > 0 ? cov / bVar : 0;

        double sAnnRet = sMean * TRADING_DAYS_PER_YEAR;
        double bAnnRet = bMean * TRADING_DAYS_PER_YEAR;
        double alpha = sAnnRet - beta * bAnnRet;

        double te = 0;
        for (int i = 0; i < n; i++) {
            double diff = strategyReturns.get(i) - benchmarkReturns.get(i);
            te += diff * diff;
        }
        double trackingError = n > 0 ? Math.sqrt(te / n) * Math.sqrt(TRADING_DAYS_PER_YEAR) : 0;
        double informationRatio = trackingError > 0 ? (sAnnRet - bAnnRet) / trackingError : 0;

        return new BenchmarkMetrics(alpha * 100, beta, informationRatio);
    }

    /** Train/Test 분할용 */
    public static PerformanceReport fromFiltered(BacktestResult result, List<Bar> bars,
                                                 Predicate<LocalDateTime> exitTimeInRange) {
        List<Trade> filtered = result.trades().stream()
                .filter(t -> exitTimeInRange.test(t.exitTime()))
                .toList();
        return compute(filtered, result.equityCurve(), bars, result.config().initialCapital(), null);
    }
}
