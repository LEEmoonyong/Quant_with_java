package backtest.walkforward;

import backtest.TestFixtures;
import backtest.engine.*;
import backtest.engine.bias.BiasPreventionConfig;
import backtest.optimization.ParamSpace;
import backtest.optimization.StrategyOptimizer;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

import static org.assertj.core.api.Assertions.*;

public class WalkForwardRunnerTest {

    @Test
    void 구간분할이_생성되고_기간별_최적화와_검증결과가_나와야한다() {
        // given
        List<Bar> bars = TestFixtures.createBarsFromCloses(10, 10, 12, 8, 9, 9, 9, 9);

        BacktestConfig btConfig = new BacktestConfig(
                1000.0, 0.0, 0.0, 0.0,
                1.0, 0.8, 1.0, 0.0,
                0.02, 0, null, null,
                BiasPreventionConfig.legacy(),
                null, null
        );
        WalkForwardConfig wfConfig = WalkForwardConfig.builder()
                .rolling()
                .trainSize(3)
                .validationSize(2)
                .stepSize(2)
                .build();

        BiFunction<String, Map<String, Object>, Strategy> creator = (type, params) -> {
            int entryIndex = params.get("entryIndex") instanceof Number n ? n.intValue() : 1;
            return ctx -> {
                if (ctx.currentIndex() == entryIndex) return new StrategySignal(Signal.BUY, null, null, 0.99, false);
                if (ctx.currentIndex() == entryIndex + 1) return new StrategySignal(Signal.SELL);
                return new StrategySignal(Signal.HOLD);
            };
        };

        ParamGrid grid = ParamGrid.builder().add("entryIndex", 1, 2).build();
        ParamSpace space = ParamSpace.builder().grid(grid).build();

        WalkForwardRunner runner = new WalkForwardRunner(btConfig, wfConfig, creator)
                .optimizationOptions(WalkForwardOptimizationOptions.builder()
                        .searchType(StrategyOptimizer.SearchType.GRID)
                        .topN(1)
                        .parallelism(1)
                        .build());

        // when
        WalkForwardReport report = runner.run("demo", space, bars);

        // then
        assertThat(report.periodCount()).isGreaterThan(0);
        assertThat(report.optimizationResults()).hasSize(report.periodCount());
        assertThat(report.validationResults()).hasSize(report.periodCount());
        assertThat(report.averageTrainReturn()).isFinite();
    }

    @Test
    void 데이터가_2개_미만이면_예외가_발생해야한다() {
        // given
        BacktestConfig btConfig = TestFixtures.config(1000, 0, 0);
        WalkForwardConfig wfConfig = WalkForwardConfig.builder().rolling().trainSize(2).validationSize(1).stepSize(1).build();
        WalkForwardRunner runner = new WalkForwardRunner(btConfig, wfConfig, (t, p) -> ctx -> new StrategySignal(Signal.HOLD));

        // when / then
        assertThatThrownBy(() -> runner.run("x", ParamSpace.builder().grid(ParamGrid.builder().build()).build(), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}

