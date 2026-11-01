package backtest.rule;

import backtest.engine.Bar;
import backtest.engine.StrategyContext;
import backtest.engine.Signal;
import backtest.engine.rule.ExitRule;

import java.util.List;

/**
 * 최대 보유 기간(바 수) 초과 시 청산.
 * Position.entryTime과 현재 bar timestamp를 사용해 보유 바 수를 추정.
 */
public class MaxBarsHoldingExitRule implements ExitRule {

    private final int maxBars;

    public MaxBarsHoldingExitRule(int maxBars) {
        this.maxBars = Math.max(1, maxBars);
    }

    @Override
    public Signal evaluate(StrategyContext ctx) {
        if (!ctx.hasPosition()) return Signal.HOLD;
        List<Bar> bars = ctx.bars();
        int i = ctx.currentIndex();
        var entryTime = ctx.position().getEntryTime();
        int entryBar = 0;
        for (int j = 0; j <= i; j++) {
            if (!bars.get(j).timestamp().isBefore(entryTime)) {
                entryBar = j;
                break;
            }
        }
        int holdingBars = i - entryBar;
        return holdingBars >= maxBars ? Signal.SELL : Signal.HOLD;
    }
}
