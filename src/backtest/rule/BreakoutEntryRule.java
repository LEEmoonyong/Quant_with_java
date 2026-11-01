package backtest.rule;

import backtest.engine.*;

import java.util.List;

/**
 * N기간 고점 돌파 진입 규칙.
 */
public class BreakoutEntryRule implements backtest.engine.rule.EntryRule {

    private final int lookbackPeriod;
    private final double breakoutConfirmPct;
    private final boolean useCloseOnly;

    public BreakoutEntryRule(int lookbackPeriod) {
        this(lookbackPeriod, 0, true);
    }

    public BreakoutEntryRule(int lookbackPeriod, double breakoutConfirmPct, boolean useCloseOnly) {
        if (lookbackPeriod < 2) {
            throw new IllegalArgumentException("lookbackPeriod는 2 이상이어야 합니다.");
        }
        this.lookbackPeriod = lookbackPeriod;
        this.breakoutConfirmPct = Math.max(0, breakoutConfirmPct);
        this.useCloseOnly = useCloseOnly;
    }

    @Override
    public Signal evaluate(StrategyContext ctx) {
        List<Bar> bars = ctx.bars();
        int i = ctx.currentIndex();
        int minBars = useCloseOnly ? lookbackPeriod + 2 : lookbackPeriod + 1;
        if (i < minBars) return Signal.HOLD;

        double resistance = Indicators.highest(bars, Math.max(0, i - lookbackPeriod), i);
        double currentPrice = ctx.currentPrice();

        boolean breakout;
        if (useCloseOnly) {
            double prevResistance = Indicators.highest(bars, Math.max(0, i - lookbackPeriod - 1), i);
            breakout = currentPrice > resistance && resistance >= prevResistance
                    && (breakoutConfirmPct <= 0 || currentPrice >= resistance * (1 + breakoutConfirmPct));
        } else {
            breakout = bars.get(i).high() > resistance
                    && (breakoutConfirmPct <= 0 || currentPrice >= resistance * (1 + breakoutConfirmPct));
        }

        return breakout ? Signal.BUY : Signal.HOLD;
    }
}
