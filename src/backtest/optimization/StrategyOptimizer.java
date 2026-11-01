package backtest.optimization;

import backtest.engine.Bar;
import backtest.engine.BacktestConfig;
import backtest.engine.Strategy;
import backtest.engine.bias.BacktestRange;
import backtest.walkforward.ParameterSet;
import backtest.walkforward.ParamGrid;
import backtest.optimization.ParamSpace;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.BiFunction;
import java.util.stream.Collectors;

/**
 * 전략 파라미터 최적화 실행기.
 * - Grid Search / Random Search
 * - 공통 ParameterEvaluationEngine 사용
 * - train/test 비율 또는 명시적 구간 지원 (Walk-Forward 연동)
 */
public class StrategyOptimizer {

    public enum SearchType {
        GRID,
        RANDOM
    }

    private final BacktestConfig backtestConfig;
    private final BiFunction<String, Map<String, Object>, Strategy> strategyCreator;

    private SearchType searchType = SearchType.GRID;
    private int randomTrials = 100;
    private int topN = 10;
    private int parallelism = Runtime.getRuntime().availableProcessors();
    private double trainRatio = 0.7;
    private OptimizationObjective objective = OptimizationObjective.defaults();

    public StrategyOptimizer(BacktestConfig backtestConfig,
                             BiFunction<String, Map<String, Object>, Strategy> strategyCreator) {
        this.backtestConfig = backtestConfig;
        this.strategyCreator = strategyCreator;
    }

    public StrategyOptimizer searchType(SearchType type) {
        this.searchType = type;
        return this;
    }

    public StrategyOptimizer randomTrials(int n) {
        this.randomTrials = Math.max(1, n);
        return this;
    }

    public StrategyOptimizer topN(int n) {
        this.topN = Math.max(1, n);
        return this;
    }

    public StrategyOptimizer parallelism(int n) {
        this.parallelism = Math.max(1, n);
        return this;
    }

    /** 학습 비율 (0~1). 0이면 OOS 검증 없음. explicit range 사용 시 무시됨 */
    public StrategyOptimizer trainRatio(double ratio) {
        this.trainRatio = Math.max(0, Math.min(1, ratio));
        return this;
    }

    public StrategyOptimizer objective(OptimizationObjective obj) {
        this.objective = obj != null ? obj : OptimizationObjective.defaults();
        return this;
    }

    /**
     * trainRatio 기반 단일 split 최적화.
     */
    public List<OptimizationRun> run(String strategyType, ParamSpace paramSpace, List<Bar> bars) {
        validateBars(bars);
        List<ParameterSet> candidates = generateCandidates(paramSpace);
        if (candidates.isEmpty()) return List.of();

        int barCount = bars.size();
        boolean useOOS = trainRatio > 0 && trainRatio < 1;
        int trainEndIdx = useOOS ? (int) Math.round((barCount - 1) * trainRatio) : barCount - 1;

        BacktestRange trainRange = BacktestRange.builder().startIndex(0).endIndex(trainEndIdx).build();
        BacktestRange testRange = useOOS && trainEndIdx < barCount - 1
                ? BacktestRange.builder().startIndex(trainEndIdx + 1).endIndex(barCount - 1).build()
                : null;

        return runInternal(strategyType, candidates, bars, trainRange, testRange);
    }

    /**
     * ParamGrid 직접 사용 (Grid Search).
     */
    public List<OptimizationRun> run(String strategyType, ParamGrid paramGrid, List<Bar> bars) {
        ParamSpace space = ParamSpace.builder().grid(paramGrid).build();
        return run(strategyType, space, bars);
    }

    /**
     * 명시적 train/test 구간으로 최적화. Walk-Forward period별 호출용.
     */
    public List<OptimizationRun> run(String strategyType, ParamSpace paramSpace, List<Bar> bars,
                                     BacktestRange trainRange, BacktestRange testRange) {
        validateBars(bars);
        List<ParameterSet> candidates = generateCandidates(paramSpace);
        if (candidates.isEmpty()) return List.of();
        return runInternal(strategyType, candidates, bars, trainRange, testRange);
    }

    /**
     * ParamGrid + 명시적 구간.
     */
    public List<OptimizationRun> run(String strategyType, ParamGrid paramGrid, List<Bar> bars,
                                     BacktestRange trainRange, BacktestRange testRange) {
        ParamSpace space = ParamSpace.builder().grid(paramGrid).build();
        return run(strategyType, space, bars, trainRange, testRange);
    }

    private void validateBars(List<Bar> bars) {
        if (bars == null || bars.size() < 2) {
            throw new IllegalArgumentException("데이터는 최소 2개 이상이어야 합니다.");
        }
    }

    private List<ParameterSet> generateCandidates(ParamSpace paramSpace) {
        return searchType == SearchType.GRID
                ? paramSpace.generateGrid()
                : paramSpace.generateRandom(randomTrials);
    }

    private List<OptimizationRun> runInternal(String strategyType, List<ParameterSet> candidates,
                                              List<Bar> bars, BacktestRange trainRange,
                                              BacktestRange testRange) {
        ParameterEvaluationEngine engine = new ParameterEvaluationEngine(
                backtestConfig, strategyCreator, objective);

        ExecutorService executor = Executors.newFixedThreadPool(parallelism);
        try {
            List<CompletableFuture<EvaluationResult>> futures = candidates.stream()
                    .map(params -> CompletableFuture.supplyAsync(() ->
                            engine.evaluate(strategyType, params, bars, trainRange, testRange), executor))
                    .toList();

            List<EvaluationResult> results = futures.stream()
                    .map(CompletableFuture::join)
                    .filter(EvaluationResult::isSuccess)
                    .collect(Collectors.toList());

            Comparator<EvaluationResult> comp = testRange != null
                    ? Comparator.comparing((EvaluationResult r) -> r.testScore() != null ? r.testScore() : Double.NEGATIVE_INFINITY,
                    Comparator.reverseOrder())
                    : Comparator.comparingDouble(EvaluationResult::trainScore).reversed();

            return results.stream()
                    .sorted(comp)
                    .limit(topN)
                    .map(this::toOptimizationRun)
                    .toList();

        } finally {
            executor.shutdown();
        }
    }

    private OptimizationRun toOptimizationRun(EvaluationResult r) {
        if (r.testMetrics() != null && r.testScore() != null) {
            return OptimizationRun.withOOS(r.params(), r.trainMetrics(), r.testMetrics(),
                    r.trainScore(), r.testScore());
        }
        return OptimizationRun.inSampleOnly(r.params(), r.trainMetrics(), r.trainScore());
    }
}
