package backtest.engine.risk;

import java.util.EnumSet;
import java.util.Set;

/**
 * 플루언트 빌더로 RiskEngine 구성. 규칙 조합형 리스크 관리.
 */
public final class RiskConfig {

    private final RiskEngine engine;

    private RiskConfig(RiskEngine engine) {
        this.engine = engine;
    }

    public static Builder builder() {
        return new Builder();
    }

    public RiskEngine toEngine() {
        return engine;
    }

    public static class Builder {
        private final RiskEngine engine = new RiskEngine();

        public Builder dailyLossLimit(double maxAmount) {
            engine.addRule(new DailyLossLimitRule(maxAmount));
            return this;
        }

        public Builder dailyLossLimitPct(double maxPct) {
            engine.addRule(new DailyLossLimitPctRule(maxPct));
            return this;
        }

        public Builder consecutiveLossLimit(int max) {
            engine.addRule(new ConsecutiveLossLimitRule(max));
            return this;
        }

        public Builder portfolioMddLimitPct(double maxMddPct, boolean forceExitOnBreach) {
            engine.addRule(new PortfolioMddLimitRule(maxMddPct, forceExitOnBreach));
            return this;
        }

        public Builder circuitBreaker(double dailyLossTriggerPct, double mddTriggerPct) {
            engine.addRule(new CircuitBreakerRule(dailyLossTriggerPct, mddTriggerPct));
            return this;
        }

        public Builder volatilitySpike(double threshold) {
            engine.addRule(new VolatilitySpikeRule(threshold));
            return this;
        }

        public Builder volatilitySpikeRelative(double multiplier) {
            engine.addRule(new VolatilitySpikeRelativeRule(multiplier));
            return this;
        }

        public Builder maxPositionCount(int max) {
            engine.addRule(new MaxPositionCountRule(max));
            return this;
        }

        public Builder concentrationLimit(double maxSymbolWeightPct, double maxSectorWeightPct) {
            engine.addRule(new ConcentrationLimitRule(maxSymbolWeightPct, maxSectorWeightPct));
            return this;
        }

        public Builder perSymbolLossLimit(double maxAmount) {
            engine.addRule(new PerSymbolLossLimitRule(maxAmount));
            return this;
        }

        public Builder regimeFilter(RegimeFilter filter) {
            engine.regimeFilter(filter);
            return this;
        }

        public Builder regimeFilter(int lookback, double volatilityThreshold) {
            engine.regimeFilter(RegimeFilter.simple(lookback, volatilityThreshold));
            return this;
        }

        public Builder blockedRegimes(MarketRegime... regimes) {
            Set<MarketRegime> set = regimes.length == 0 ? Set.of() : EnumSet.of(regimes[0], regimes);
            engine.addRule(new RegimeFilterRule(set));
            return this;
        }

        public Builder volatilityLookback(int bars) {
            engine.volatilityLookback(bars);
            return this;
        }

        public RiskConfig build() {
            return new RiskConfig(engine);
        }

        public RiskEngine buildEngine() {
            return build().toEngine();
        }
    }
}
