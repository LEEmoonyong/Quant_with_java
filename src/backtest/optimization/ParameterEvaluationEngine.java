package backtest.optimization;

import backtest.engine.*;
import backtest.engine.bias.BacktestRange;
import backtest.walkforward.ParameterSet;

import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

/**
 * 단일 파라미터 조합 평가 엔진.
 * train/test 분할, walk-forward period 등 공통 평가 로직 제공.
 * Optimization / WalkForward 모두에서 사용.
 */
public class ParameterEvaluationEngine {

    private final BacktestConfig config;
    private final BiFunction<String, Map<String, Object>, Strategy> strategyCreator;
    private final OptimizationObjective objective;

    public ParameterEvaluationEngine(BacktestConfig config,
                                    BiFunction<String, Map<String, Object>, Strategy> strategyCreator,
                                    OptimizationObjective objective) {
        this.config = config;
        this.strategyCreator = strategyCreator;
        this.objective = objective != null ? objective : OptimizationObjective.defaults();
    }

    /**
     * 단일 후보 평가. train 구간 필수, test 구간 선택.
     *
     * @param testRange null이면 train만 평가 (testScore null)
     */
    public EvaluationResult evaluate(String strategyType, ParameterSet params,
                                     List<Bar> bars, BacktestRange trainRange,
                                     BacktestRange testRange) {
        try {
            Strategy strategy = strategyCreator.apply(strategyType, params.toMap());
            BacktestEngine engine = new BacktestEngine(config);

            BacktestRange train = BacktestRange.builder()
                    .startIndex(trainRange.startIndex())
                    .endIndex(trainRange.endIndex())
                    .build();

            BacktestResult trainResult = engine.run(strategy, bars, null, train, null);
            double trainScore = objective.score(trainResult.metrics());

            if (testRange == null) {
                return EvaluationResult.success(params, trainResult.metrics(), null, trainScore, null);
            }

            BacktestRange test = BacktestRange.builder()
                    .startIndex(testRange.startIndex())
                    .endIndex(testRange.endIndex())
                    .build();

            BacktestResult testResult = engine.run(strategy, bars, null, test, null);
            double testScore = objective.score(testResult.metrics());
            return EvaluationResult.success(params, trainResult.metrics(), testResult.metrics(),
                    trainScore, testScore);

        } catch (Exception e) {
            return EvaluationResult.failure(params, e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
        }
    }
}
