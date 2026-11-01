package backtest.rule;

import backtest.engine.Bar;
import backtest.engine.Indicators;
import backtest.engine.Signal;
import backtest.engine.StrategyContext;
import backtest.engine.rule.EntryRule;

import java.util.List;

/**
 * Inside bar breakout: 전일 high < 전전일 high && 전일 low > 전전일 low 인 inside bar 후
 * 당일 고점 돌파 시 진입.
 */
public class InsideBarBreakoutEntryRule implements EntryRule {

    @Override
    public Signal evaluate(StrategyContext ctx) {
        List<Bar> bars = ctx.bars();
        int i = ctx.currentIndex();
        if (i < 2) return Signal.HOLD;

        Bar prev = bars.get(i - 1);
        Bar prev2 = bars.get(i - 2);
        Bar curr = bars.get(i);

        boolean insideBar = prev.high() < prev2.high() && prev.low() > prev2.low();
        if (!insideBar) return Signal.HOLD;

        boolean breakoutUp = curr.close() > prev2.high();
        return breakoutUp ? Signal.BUY : Signal.HOLD;
    }
}
