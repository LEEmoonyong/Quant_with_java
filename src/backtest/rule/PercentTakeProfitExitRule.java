package backtest.rule;

import backtest.engine.Position;
import backtest.engine.Signal;
import backtest.engine.StrategyContext;
import backtest.engine.rule.ExitRule;

/**
 * 진입가 대비 N% 익절 시 청산.
 */
public class PercentTakeProfitExitRule implements ExitRule {

    private final double pct;

    public PercentTakeProfitExitRule(double pct) {
        if (pct <= 0 || pct > 1000) throw new IllegalArgumentException("pct는 0~1000 사이여야 합니다.");
        this.pct = pct / 100.0;
    }

    @Override
    public Signal evaluate(StrategyContext ctx) {
        if (!ctx.hasPosition()) return Signal.HOLD;
        Position pos = ctx.position();
        double entry = pos.getEntryPrice();
        double current = ctx.currentPrice();
        if (pos.isLong() && current >= entry * (1 + pct)) return Signal.SELL;
        if (pos.isShort() && current <= entry * (1 - pct)) return Signal.COVER;
        return Signal.HOLD;
    }
}
