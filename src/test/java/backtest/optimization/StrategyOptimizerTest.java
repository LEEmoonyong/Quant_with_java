package backtest.optimization;

import backtest.TestFixtures;
import backtest.engine.*;
import backtest.engine.bias.BiasPreventionConfig;
import backtest.walkforward.ParamGrid;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

import static org.assertj.core.api.Assertions.*;

public class StrategyOptimizerTest {

    @Test
    void 그리드서치에서_더좋은_파라미터가_상위에_와야한다() {
        // given
        // entryIndex=1: 10->12 (승), entryIndex=2: 12->8 (패)
        List<Bar> bars = TestFixtures.createBarsFromCloses(10, 10, 12, 8, 8, 8);

        BacktestConfig btConfig = new BacktestConfig(
                1000.0, 0.0, 0.0, 0.0,
                1.0, 0.8, 1.0, 0.0,
                0.02, 0, null, null,
                BiasPreventionConfig.legacy(),
                null, null
        );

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

        StrategyOptimizer opt = new StrategyOptimizer(btConfig, creator)
                .searchType(StrategyOptimizer.SearchType.GRID)
                .topN(2)
                .parallelism(1)
                // 거래 수 페널티가 결과를 압도하지 않게 minTrades를 0으로 둔다
                .objective(OptimizationObjective.builder().minTrades(0).build());

        // when
        List<OptimizationRun> runs = opt.run("demo", space, bars);

        // then
        assertThat(runs).hasSize(2);
        assertThat(runs.get(0).params().get("entryIndex")).isEqualTo(1);
        assertThat(runs.get(0).inSampleMetrics().totalReturnPct())
                .isGreaterThan(runs.get(1).inSampleMetrics().totalReturnPct());
    }

    @Test
    void 데이터가_2개_미만이면_예외가_발생해야한다() {
        // given
        StrategyOptimizer opt = new StrategyOptimizer(TestFixtures.config(1000, 0, 0), (t, p) -> ctx -> new StrategySignal(Signal.HOLD));
        ParamSpace space = ParamSpace.builder().grid(ParamGrid.builder().build()).build();

        // when / then
        assertThatThrownBy(() -> opt.run("x", space, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}

