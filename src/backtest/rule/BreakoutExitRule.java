package backtest.rule;

import backtest.engine.*;

import java.util.List;

/**
 * N기간 저점 이탈 청산 규칙.
 */
public class BreakoutExitRule implements backtest.engine.rule.ExitRule {

    private final int lookbackPeriod;
    private final boolean useCloseOnly;

    public BreakoutExitRule(int lookbackPeriod) {
        this(lookbackPeriod, true);
    }

    public BreakoutExitRule(int lookbackPeriod, boolean useCloseOnly) {
        if (lookbackPeriod < 2) {
            throw new IllegalArgumentException("lookbackPeriod는 2 이상이어야 합니다.");
        }
        this.lookbackPeriod = lookbackPeriod;
        this.useCloseOnly = useCloseOnly;
    }

    @Override
    public Signal evaluate(StrategyContext ctx) {
        List<Bar> bars = ctx.bars();
        int i = ctx.currentIndex();
        if (i < lookbackPeriod + 1) return Signal.HOLD;

        double support = Indicators.lowest(bars, i - lookbackPeriod, i);
        double currentPrice = ctx.currentPrice();

        boolean breakdown = useCloseOnly
                ? currentPrice < support
                : bars.get(i).low() < support;

        return breakdown ? Signal.SELL : Signal.HOLD;
    }
}
