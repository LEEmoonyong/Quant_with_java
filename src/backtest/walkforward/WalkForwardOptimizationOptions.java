package backtest.walkforward;

import backtest.optimization.OptimizationObjective;
import backtest.optimization.StrategyOptimizer;

/**
 * Walk-Forward 구간별 최적화 옵션.
 * StrategyOptimizer와 동일한 search/objective 설정.
 */
public record WalkForwardOptimizationOptions(
        StrategyOptimizer.SearchType searchType,
        int randomTrials,
        int topN,
        int parallelism,
        OptimizationObjective objective
) {
    public static final int USE_CPU_COUNT = -1;

    public static WalkForwardOptimizationOptions defaults() {
        return new WalkForwardOptimizationOptions(
                StrategyOptimizer.SearchType.GRID,
                100,
                1,
                USE_CPU_COUNT,
                OptimizationObjective.defaults()
        );
    }

    public int effectiveParallelism() {
        return parallelism == USE_CPU_COUNT ? Runtime.getRuntime().availableProcessors() : parallelism;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private StrategyOptimizer.SearchType searchType = StrategyOptimizer.SearchType.GRID;
        private int randomTrials = 100;
        private int topN = 1;
        private int parallelism = USE_CPU_COUNT;
        private OptimizationObjective objective = OptimizationObjective.defaults();

        public Builder searchType(StrategyOptimizer.SearchType type) {
            this.searchType = type;
            return this;
        }

        public Builder randomTrials(int n) {
            this.randomTrials = Math.max(1, n);
            return this;
        }

        public Builder topN(int n) {
            this.topN = Math.max(1, n);
            return this;
        }

        public Builder parallelism(int n) {
            this.parallelism = n;
            return this;
        }

        public Builder objective(OptimizationObjective obj) {
            this.objective = obj != null ? obj : OptimizationObjective.defaults();
            return this;
        }

        public WalkForwardOptimizationOptions build() {
            return new WalkForwardOptimizationOptions(searchType, randomTrials, topN, parallelism, objective);
        }
    }
}
