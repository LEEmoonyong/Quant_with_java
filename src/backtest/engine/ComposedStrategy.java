package backtest.engine;

import backtest.engine.rule.*;
import backtest.engine.sizing.FixedPercentSizing;
import backtest.engine.sizing.PositionSizingStrategy;

import java.util.ArrayList;
import java.util.List;

/**
 * EntryRule, ExitRule, Filter 조합으로 전략을 구성하는 조립형 전략.
 * 기존 Strategy 인터페이스 구현 — BacktestEngine과 동일하게 동작.
 */
public final class ComposedStrategy implements Strategy {

    private final EntryRule entryRule;
    private final ExitRule exitRule;
    private final List<Filter> filters;
    private final RiskOverlay riskOverlay;
    private final double stopLossPct;
    private final double takeProfitPct;
    private final double trailingStopPct;
    private final double positionSizePct;
    private final PositionSizingStrategy sizingStrategy;
    private final String name;

    private ComposedStrategy(Builder b) {
        this.entryRule = b.entryRule;
        this.exitRule = b.exitRule;
        this.filters = List.copyOf(b.filters);
        this.riskOverlay = b.riskOverlay != null ? b.riskOverlay : RiskOverlay.passThrough();
        this.stopLossPct = b.stopLossPct;
        this.takeProfitPct = b.takeProfitPct;
        this.trailingStopPct = b.trailingStopPct >= 0 ? b.trailingStopPct : 0;
        this.positionSizePct = Math.min(1, Math.max(0, b.positionSizePct));
        this.sizingStrategy = b.sizingStrategy != null ? b.sizingStrategy : FixedPercentSizing.of(this.positionSizePct);
        this.name = b.name != null ? b.name : "ComposedStrategy";
    }

    public static Builder builder() {
        return new Builder();
    }

    @Override
    public StrategySignal getSignal(StrategyContext ctx) {
        if (ctx.hasPosition()) {
            return evaluateExit(ctx);
        } else {
            return evaluateEntry(ctx);
        }
    }

    private StrategySignal evaluateEntry(StrategyContext ctx) {
        for (Filter f : filters) {
            if (!f.allow(ctx)) {
                return new StrategySignal(Signal.HOLD);
            }
        }
        Signal sig = entryRule.evaluate(ctx);
        if (sig == Signal.HOLD) {
            return new StrategySignal(Signal.HOLD);
        }
        StrategySignal ss = toStrategySignal(sig, true);
        return riskOverlay.apply(ctx, ss);
    }

    private StrategySignal evaluateExit(StrategyContext ctx) {
        Signal sig = exitRule.evaluate(ctx);
        if (sig == Signal.HOLD) {
            return new StrategySignal(Signal.HOLD);
        }
        StrategySignal ss = toStrategySignal(sig, false);
        return riskOverlay.apply(ctx, ss);
    }

    private StrategySignal toStrategySignal(Signal sig, boolean isEntry) {
        boolean isShort = sig == Signal.SHORT || sig == Signal.COVER;
        if (isEntry && (sig == Signal.BUY || sig == Signal.SHORT)) {
            return new StrategySignal(
                    sig == Signal.SHORT ? Signal.BUY : sig,
                    stopLossPct, takeProfitPct, trailingStopPct > 0 ? trailingStopPct : null, positionSizePct,
                    sig == Signal.SHORT);
        }
        if (!isEntry && (sig == Signal.SELL || sig == Signal.COVER)) {
            return new StrategySignal(sig, null, null, null, positionSizePct, isShort);
        }
        return new StrategySignal(Signal.HOLD);
    }

    @Override
    public PositionSizingStrategy positionSizingStrategy() {
        return sizingStrategy;
    }

    @Override
    public String name() {
        return name;
    }

    public static class Builder {
        private EntryRule entryRule;
        private ExitRule exitRule;
        private final List<Filter> filters = new ArrayList<>();
        private RiskOverlay riskOverlay;
        private double stopLossPct = 0.05;
        private double takeProfitPct = 0.15;
        private double trailingStopPct = 0;
        private double positionSizePct = 0.99;
        private PositionSizingStrategy sizingStrategy;
        private String name;

        public Builder entryRule(EntryRule r) {
            this.entryRule = r;
            return this;
        }

        public Builder exitRule(ExitRule r) {
            this.exitRule = r;
            return this;
        }

        public Builder filter(Filter f) {
            this.filters.add(f);
            return this;
        }

        public Builder filters(List<Filter> fs) {
            this.filters.addAll(fs != null ? fs : List.of());
            return this;
        }

        public Builder riskOverlay(RiskOverlay r) {
            this.riskOverlay = r;
            return this;
        }

        public Builder stopLossPct(double pct) {
            this.stopLossPct = pct;
            return this;
        }

        public Builder takeProfitPct(double pct) {
            this.takeProfitPct = pct;
            return this;
        }

        public Builder trailingStopPct(double pct) {
            this.trailingStopPct = pct >= 0 ? pct : 0;
            return this;
        }

        public Builder positionSizePct(double pct) {
            this.positionSizePct = pct;
            return this;
        }

        public Builder sizingStrategy(PositionSizingStrategy s) {
            this.sizingStrategy = s;
            return this;
        }

        public Builder name(String n) {
            this.name = n;
            return this;
        }

        public ComposedStrategy build() {
            if (entryRule == null) throw new IllegalArgumentException("entryRule은 필수입니다.");
            if (exitRule == null) throw new IllegalArgumentException("exitRule은 필수입니다.");
            return new ComposedStrategy(this);
        }
    }
}
