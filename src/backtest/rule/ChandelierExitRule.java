package backtest.rule;

import backtest.engine.*;
import backtest.engine.indicator.IndicatorService;
import backtest.engine.rule.ExitRule;

import java.util.List;

/**
 * Chandelier Exit: 최고가(롱) - ATR*multiplier 선 아래로 가격이 내려오면 청산.
 */
public class ChandelierExitRule implements ExitRule {

    private final int atrPeriod;
    private final double multiplier;

    public ChandelierExitRule(int atrPeriod, double multiplier) {
        this.atrPeriod = Math.max(2, atrPeriod);
        this.multiplier = Math.max(0.5, multiplier);
    }

    @Override
    public Signal evaluate(StrategyContext ctx) {
        if (!ctx.hasPosition()) return Signal.HOLD;
        List<Bar> bars = ctx.bars();
        int i = ctx.currentIndex();
        if (i < atrPeriod) return Signal.HOLD;

        double atr = atrAt(ctx, bars, i);
        if (atr <= 0) return Signal.HOLD;

        int lookback = Math.min(100, i);
        int from = Math.max(0, i - lookback);
        double highest = Indicators.highest(bars, from, i + 1);
        double chandelier = highest - atr * multiplier;

        Position pos = ctx.position();
        double price = ctx.currentPrice();

        if (pos.isLong() && price < chandelier) return Signal.SELL;
        if (!pos.isLong()) {
            double lowest = Indicators.lowest(bars, from, i + 1);
            double chandelierShort = lowest + atr * multiplier;
            if (price > chandelierShort) return Signal.COVER;
        }
        return Signal.HOLD;
    }

    private double atrAt(StrategyContext ctx, List<Bar> bars, int index) {
        var svc = ctx.indicatorService();
        if (svc != null && index >= 0 && index < bars.size()) {
            return svc.atrAt(bars, atrPeriod, index);
        }
        return Indicators.atr(bars, Math.max(0, index - atrPeriod), index + 1, atrPeriod);
    }
}
