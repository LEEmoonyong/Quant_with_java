package backtest.rule;

import backtest.engine.Bar;
import backtest.engine.Indicators;
import backtest.engine.Signal;
import backtest.engine.StrategyContext;
import backtest.engine.rule.EntryRule;

import java.util.List;

/**
 * Higher high breakout: N일 고점이 이전 N일 고점보다 높고, 가격이 새 고점을 돌파.
 */
public class HigherHighBreakoutEntryRule implements EntryRule {

    private final int lookbackPeriod;

    public HigherHighBreakoutEntryRule(int lookbackPeriod) {
        this.lookbackPeriod = Math.max(2, lookbackPeriod);
    }

    @Override
    public Signal evaluate(StrategyContext ctx) {
        List<Bar> bars = ctx.bars();
        int i = ctx.currentIndex();
        int need = lookbackPeriod * 2 + 1;
        if (i < need) return Signal.HOLD;

        int from1 = i - lookbackPeriod;
        int to1 = i;
        int from2 = i - lookbackPeriod * 2;
        int to2 = i - lookbackPeriod;

        double high1 = Indicators.highest(bars, from1, to1);
        double high2 = Indicators.highest(bars, from2, to2);

        if (high1 <= high2) return Signal.HOLD;

        double currentPrice = ctx.currentPrice();
        return currentPrice > high1 ? Signal.BUY : Signal.HOLD;
    }
}
