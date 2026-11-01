package backtest.optimization;

import backtest.engine.PerformanceMetrics;

import java.util.function.ToDoubleFunction;

/**
 * 최적화 목표 함수.
 * Sharpe, MDD, Profit Factor, Trade Count를 가중치로 조합.
 */
public final class OptimizationObjective {

    private final double sharpeWeight;
    private final double mddWeight;           // MDD는 낮을수록 좋음 → 부호 반전
    private final double profitFactorWeight;
    private final double tradeCountWeight;
    private final int minTrades;              // 최소 거래 수 미만이면 페널티

    private OptimizationObjective(double sharpeWeight, double mddWeight,
                                  double profitFactorWeight, double tradeCountWeight,
                                  int minTrades) {
        this.sharpeWeight = sharpeWeight;
        this.mddWeight = mddWeight;
        this.profitFactorWeight = profitFactorWeight;
        this.tradeCountWeight = tradeCountWeight;
        this.minTrades = Math.max(0, minTrades);
    }

    /**
     * PerformanceMetrics → 최대화할 스코어.
     */
    public double score(PerformanceMetrics m) {
        double sharpe = Double.isFinite(m.sharpeRatio()) ? Math.max(-3, Math.min(5, m.sharpeRatio())) : -10;
        double mddNorm = -m.maxDrawdownPct() / 100.0;  // -50% MDD → 0.5, 낮을수록 좋음
        double pf = m.profitFactor() >= Double.POSITIVE_INFINITY ? 10.0
                : Double.isFinite(m.profitFactor()) ? Math.min(10, m.profitFactor()) : 0;
        double tc = Math.log1p(Math.max(0, m.totalTrades()));  // 로그로 과도한 거래 억제

        double penalty = m.totalTrades() < minTrades ? -100 * (minTrades - m.totalTrades()) : 0;

        return sharpeWeight * sharpe + mddWeight * mddNorm + profitFactorWeight * pf
                + tradeCountWeight * tc + penalty;
    }

    public ToDoubleFunction<PerformanceMetrics> asFunction() {
        return this::score;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** 기본: Sharpe 1.0, MDD 0.5, PF 0.3, TradeCount 0.1, minTrades 5 */
    public static OptimizationObjective defaults() {
        return builder().build();
    }

    public static class Builder {
        private double sharpeWeight = 1.0;
        private double mddWeight = 0.5;
        private double profitFactorWeight = 0.3;
        private double tradeCountWeight = 0.1;
        private int minTrades = 5;

        public Builder sharpeWeight(double w) {
            this.sharpeWeight = w;
            return this;
        }

        public Builder mddWeight(double w) {
            this.mddWeight = w;
            return this;
        }

        public Builder profitFactorWeight(double w) {
            this.profitFactorWeight = w;
            return this;
        }

        public Builder tradeCountWeight(double w) {
            this.tradeCountWeight = w;
            return this;
        }

        public Builder minTrades(int n) {
            this.minTrades = n;
            return this;
        }

        public OptimizationObjective build() {
            return new OptimizationObjective(sharpeWeight, mddWeight, profitFactorWeight, tradeCountWeight, minTrades);
        }
    }
}
