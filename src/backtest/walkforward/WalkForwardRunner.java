package backtest.walkforward;

import backtest.engine.*;
import backtest.engine.bias.BacktestRange;
import backtest.optimization.OptimizationObjective;
import backtest.optimization.OptimizationRun;
import backtest.optimization.ParamSpace;
import backtest.optimization.StrategyOptimizer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

/**
 * Walk-Forward 검증 실행기.
 * StrategyOptimizer를 사용해 구간별 최적화·검증을 통합 실행.
 * 동일한 objective, candidate generation 규칙 사용.
 */
public class WalkForwardRunner {

    private final BacktestConfig backtestConfig;
    private final WalkForwardConfig wfConfig;
    private final BiFunction<String, Map<String, Object>, Strategy> strategyCreator;
    private WalkForwardOptimizationOptions optOptions = WalkForwardOptimizationOptions.defaults();

    public WalkForwardRunner(BacktestConfig backtestConfig, WalkForwardConfig wfConfig,
                             BiFunction<String, Map<String, Object>, Strategy> strategyCreator) {
        this.backtestConfig = backtestConfig;
        this.wfConfig = wfConfig;
        this.strategyCreator = strategyCreator;
    }

    public WalkForwardRunner optimizationOptions(WalkForwardOptimizationOptions opts) {
        this.optOptions = opts != null ? opts : WalkForwardOptimizationOptions.defaults();
        return this;
    }

    /** OptimizationObjective 사용 (기본: Sharpe+MDD+PF+TradeCount 복합) */
    public WalkForwardRunner objective(OptimizationObjective objective) {
        this.optOptions = WalkForwardOptimizationOptions.builder()
                .searchType(optOptions.searchType())
                .randomTrials(optOptions.randomTrials())
                .topN(optOptions.topN())
                .parallelism(optOptions.parallelism())
                .objective(objective)
                .build();
        return this;
    }

    /**
     * Walk-Forward 검증 실행.
     * ParamSpace(제약조건, Random Search) 지원. ParamGrid로 변환 가능.
     */
    public WalkForwardReport run(String strategyType, ParamSpace paramSpace, List<Bar> bars) {
        return runInternal(strategyType, paramSpace, bars);
    }

    /** ParamGrid 직접 사용 (기존 API 호환). */
    public WalkForwardReport run(String strategyType, ParamGrid paramGrid, List<Bar> bars) {
        ParamSpace space = ParamSpace.builder().grid(paramGrid).build();
        return runInternal(strategyType, space, bars);
    }

    private WalkForwardReport runInternal(String strategyType, ParamSpace paramSpace, List<Bar> bars) {
        validateInputs(bars);

        List<WalkForwardPeriod> periods = wfConfig.buildPeriods(bars.size());
        if (periods.isEmpty()) {
            throw new IllegalArgumentException(
                    "설정된 구간이 없습니다. trainSize+validationSize가 데이터 길이를 초과합니다.");
        }

        StrategyOptimizer optimizer = createOptimizer();

        List<OptimizationResult> optResults = new ArrayList<>();
        List<ValidationResult> valResults = new ArrayList<>();

        for (WalkForwardPeriod period : periods) {
            BacktestRange trainRange = BacktestRange.builder()
                    .startIndex(period.trainStartIndex())
                    .endIndex(period.trainEndIndex())
                    .build();
            BacktestRange valRange = BacktestRange.builder()
                    .startIndex(period.validationStartIndex())
                    .endIndex(period.validationEndIndex())
                    .build();

            List<OptimizationRun> runs = optimizer.run(strategyType, paramSpace, bars, trainRange, valRange);
            if (runs.isEmpty()) {
                throw new IllegalStateException(
                        "구간 " + period.periodIndex() + "에서 유효한 파라미터 조합이 없습니다.");
            }

            OptimizationRun best = runs.get(0);
            optResults.add(new OptimizationResult(
                    best.params(),
                    best.inSampleMetrics(),
                    best.inSampleScore(),
                    period.periodIndex()));

            Double valScore = best.hasOutOfSample() ? best.outOfSampleScore() : null;
            valResults.add(ValidationResult.of(
                    best.params(),
                    best.hasOutOfSample() ? best.outOfSampleMetrics() : null,
                    valScore,
                    period.periodIndex()));
        }

        return new WalkForwardReport(strategyType, wfConfig, optResults, valResults);
    }

    private void validateInputs(List<Bar> bars) {
        if (bars == null || bars.size() < 2) {
            throw new IllegalArgumentException("데이터는 최소 2개 이상이어야 합니다.");
        }
    }

    private StrategyOptimizer createOptimizer() {
        StrategyOptimizer optimizer = new StrategyOptimizer(backtestConfig, strategyCreator)
                .searchType(optOptions.searchType())
                .topN(optOptions.topN())
                .parallelism(optOptions.effectiveParallelism())
                .objective(optOptions.objective());
        if (optOptions.searchType() == StrategyOptimizer.SearchType.RANDOM) {
            optimizer.randomTrials(optOptions.randomTrials());
        }
        return optimizer;
    }
}
