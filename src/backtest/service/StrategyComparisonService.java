package backtest.service;

import backtest.engine.*;
import backtest.engine.indicator.IndicatorService;

import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

/**
 * 여러 전략을 동시에 실행하고 성과를 비교하는 서비스.
 * 멀티스레드를 사용해 병렬 백테스트를 수행한다.
 */
public class StrategyComparisonService {

    private final BacktestConfig config;
    private final int threadPoolSize;

    public StrategyComparisonService(BacktestConfig config) {
        this(config, Runtime.getRuntime().availableProcessors());
    }

    public StrategyComparisonService(BacktestConfig config, int threadPoolSize) {
        this.config = config;
        this.threadPoolSize = Math.max(1, threadPoolSize);
    }

    /**
     * 여러 전략을 병렬로 실행하고 결과를 비교한다.
     * 전체 BacktestResult 포함 (equityCurve, extendedMetrics, trades).
     */
    public List<CompareResult> compare(List<Strategy> strategies, List<Bar> bars) {
        if (strategies == null || strategies.isEmpty()) {
            return Collections.emptyList();
        }
        if (bars == null || bars.size() < 2) {
            throw new IllegalArgumentException("데이터는 최소 2개 이상이어야 합니다.");
        }

        List<Bar> barsCopy = List.copyOf(bars);
        IndicatorService indicatorService = new IndicatorService();
        BacktestEngine engine = new BacktestEngine(config);
        ExecutorService executor = Executors.newFixedThreadPool(threadPoolSize);

        try {
            List<CompletableFuture<CompareResult>> futures = strategies.stream()
                    .map(strategy -> CompletableFuture.supplyAsync(
                            () -> runAndMap(strategy, barsCopy, engine, indicatorService),
                            executor
                    ))
                    .toList();

            return futures.stream()
                    .map(CompletableFuture::join)
                    .toList();
        } finally {
            executor.shutdown();
        }
    }

    private CompareResult runAndMap(Strategy strategy, List<Bar> bars, BacktestEngine engine,
                                    IndicatorService indicatorService) {
        BacktestResult result = engine.run(strategy, bars, indicatorService);
        return new CompareResult(strategy.name(), result);
    }

    /**
     * 수익률 기준 내림차순 정렬 (높은 수익률 우선)
     */
    public static List<StrategyResult> sortByTotalReturn(List<StrategyResult> results) {
        return results.stream()
                .sorted(Comparator.comparingDouble(StrategyResult::totalReturn).reversed())
                .collect(Collectors.toList());
    }

    /**
     * 샤프 비율 기준 내림차순 정렬 (높은 샤프 우선)
     */
    public static List<StrategyResult> sortBySharpeRatio(List<StrategyResult> results) {
        return results.stream()
                .sorted(Comparator.comparingDouble(StrategyResult::sharpeRatio).reversed())
                .collect(Collectors.toList());
    }

    /**
     * MDD 기준 오름차순 정렬 (낮은 MDD 우선, 즉 낮은 리스크 우선)
     */
    public static List<StrategyResult> sortByMaxDrawdown(List<StrategyResult> results) {
        return results.stream()
                .sorted(Comparator.comparingDouble(StrategyResult::maxDrawdown))
                .collect(Collectors.toList());
    }

    /**
     * 승률 기준 내림차순 정렬
     */
    public static List<StrategyResult> sortByWinRate(List<StrategyResult> results) {
        return results.stream()
                .sorted(Comparator.comparingDouble(StrategyResult::winRate).reversed())
                .collect(Collectors.toList());
    }

    /**
     * 거래 횟수 기준 내림차순 정렬 (많은 거래 우선)
     */
    public static List<StrategyResult> sortByTradeCount(List<StrategyResult> results) {
        return results.stream()
                .sorted(Comparator.comparingInt(StrategyResult::tradeCount).reversed())
                .collect(Collectors.toList());
    }

    /**
     * 복합 점수로 정렬. (수익률 가중치 - MDD 가중치 + 샤프 가중치)
     * 기본: 수익률 0.4, MDD -0.3, 샤프 0.3
     */
    public static List<StrategyResult> sortByScore(List<StrategyResult> results) {
        return sortByScore(results, 0.4, 0.3, 0.3);
    }

    public static List<StrategyResult> sortByScore(
            List<StrategyResult> results,
            double returnWeight,
            double mddWeight,
            double sharpeWeight
    ) {
        double maxReturn = results.stream().mapToDouble(StrategyResult::totalReturn).max().orElse(1);
        double maxMdd = results.stream().mapToDouble(StrategyResult::maxDrawdown).max().orElse(1);
        double maxSharpe = results.stream().mapToDouble(StrategyResult::sharpeRatio).max().orElse(1);

        if (maxReturn == 0) maxReturn = 1;
        if (maxMdd == 0) maxMdd = 1;
        if (maxSharpe == 0) maxSharpe = 1;

        double finalMaxReturn = maxReturn;
        double finalMaxMdd = maxMdd;
        double finalMaxSharpe = maxSharpe;

        return results.stream()
                .sorted((a, b) -> Double.compare(score(b, returnWeight, mddWeight, sharpeWeight,
                                finalMaxReturn, finalMaxMdd, finalMaxSharpe),
                        score(a, returnWeight, mddWeight, sharpeWeight,
                                finalMaxReturn, finalMaxMdd, finalMaxSharpe)))
                .collect(Collectors.toList());
    }

    private static double score(
            StrategyResult r,
            double returnWeight,
            double mddWeight,
            double sharpeWeight,
            double maxReturn,
            double maxMdd,
            double maxSharpe
    ) {
        double returnScore = (r.totalReturn() / maxReturn) * returnWeight;
        double mddScore = (1 - r.maxDrawdown() / maxMdd) * mddWeight;
        double sharpeScore = (r.sharpeRatio() / maxSharpe) * sharpeWeight;
        return returnScore + mddScore + sharpeScore;
    }
}
