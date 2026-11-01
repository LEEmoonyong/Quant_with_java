package backtest;

import backtest.api.service.StrategyFactory;
import backtest.engine.Bar;
import backtest.engine.BacktestConfig;
import backtest.optimization.*;
import backtest.walkforward.ParamGrid;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * StrategyOptimizer 사용 예시.
 */
public class OptimizationDemo {

    public static void main(String[] args) {
        List<Bar> bars = createSampleBars(500);
        BacktestConfig config = BacktestConfig.defaults();

        // ----- 1. Grid Search (제약 조건 포함) -----
        ParamGrid grid = ParamGrid.builder()
                .add("shortPeriod", 5, 10, 15)
                .add("longPeriod", 20, 30, 40)
                .add("stopLossPct", 0.03, 0.05, 0.08)
                .add("takeProfitPct", 0.10, 0.15)
                .build();

        ParamSpace space = ParamSpace.builder()
                .grid(grid)
                .constraint(p -> ParamSpace.getInt(p, "shortPeriod", 0) < ParamSpace.getInt(p, "longPeriod", 100))
                .build();

        StrategyOptimizer optimizer = new StrategyOptimizer(config, StrategyFactory::create)
                .searchType(StrategyOptimizer.SearchType.GRID)
                .topN(5)
                .parallelism(4)
                .trainRatio(0.7)
                .objective(OptimizationObjective.builder()
                        .sharpeWeight(1.0)
                        .mddWeight(0.5)
                        .profitFactorWeight(0.3)
                        .tradeCountWeight(0.1)
                        .minTrades(5)
                        .build());

        List<OptimizationRun> gridResults = optimizer.run("MA_CROSSOVER", space, bars);

        System.out.println("=== Grid Search (제약: shortPeriod < longPeriod) ===");
        System.out.println("Top " + gridResults.size() + " 결과:");
        for (int i = 0; i < gridResults.size(); i++) {
            OptimizationRun r = gridResults.get(i);
            System.out.printf("%d. Params: %s%n", i + 1, r.params());
            System.out.printf("   IS  | 수익: %.2f%% | Sharpe: %.2f | MDD: %.2f%% | PF: %.2f | 거래: %d%n",
                    r.inSampleMetrics().totalReturnPct(), r.inSampleMetrics().sharpeRatio(),
                    r.inSampleMetrics().maxDrawdownPct(), r.inSampleMetrics().profitFactor(),
                    r.inSampleMetrics().totalTrades());
            if (r.hasOutOfSample()) {
                System.out.printf("   OOS | 수익: %.2f%% | Sharpe: %.2f | MDD: %.2f%% | PF: %.2f | 거래: %d%n",
                        r.outOfSampleMetrics().totalReturnPct(), r.outOfSampleMetrics().sharpeRatio(),
                        r.outOfSampleMetrics().maxDrawdownPct(), r.outOfSampleMetrics().profitFactor(),
                        r.outOfSampleMetrics().totalTrades());
            }
            System.out.println();
        }

        // ----- 2. Random Search -----
        ParamSpace randomSpace = ParamSpace.builder()
                .addIntRange("shortPeriod", 3, 20)
                .addIntRange("longPeriod", 15, 50)
                .addDoubleRange("stopLossPct", 0.02, 0.10)
                .addDoubleRange("takeProfitPct", 0.08, 0.25)
                .constraint(p -> ParamSpace.getInt(p, "shortPeriod", 0) < ParamSpace.getInt(p, "longPeriod", 100))
                .build();

        List<OptimizationRun> randomResults = optimizer
                .searchType(StrategyOptimizer.SearchType.RANDOM)
                .randomTrials(50)
                .run("MA_CROSSOVER", randomSpace, bars);

        System.out.println("=== Random Search (50회) ===");
        for (int i = 0; i < Math.min(3, randomResults.size()); i++) {
            OptimizationRun r = randomResults.get(i);
            System.out.printf("%d. %s | OOS Sharpe: %.2f%n", i + 1, r.params(),
                    r.hasOutOfSample() ? r.outOfSampleMetrics().sharpeRatio() : r.inSampleMetrics().sharpeRatio());
        }
    }

    private static List<Bar> createSampleBars(int count) {
        List<Bar> bars = new ArrayList<>();
        LocalDateTime base = LocalDateTime.of(2024, 1, 1, 9, 0);
        double price = 100;
        for (int i = 0; i < count; i++) {
            double change = (Math.random() - 0.48) * 2;
            double open = price;
            price = price * (1 + change / 100);
            double high = Math.max(open, price) * 1.01;
            double low = Math.min(open, price) * 0.99;
            bars.add(new Bar(base.plusDays(i), open, high, low, price, 1_000_000));
        }
        return bars;
    }
}
