package backtest.rule;

import backtest.engine.*;
import backtest.engine.indicator.IndicatorService;
import backtest.engine.rule.ExitRule;

import java.util.List;

/**
 * ATR 배수 기반 트레일링 스탑.
 * 진입 후 최고가(롱) 또는 최저가(숏) 대비 ATR*multiplier 이상 회귀 시 청산.
 */
public class AtrTrailingStopExitRule implements ExitRule {

    private final int atrPeriod;
    private final double multiplier;

    public AtrTrailingStopExitRule(int atrPeriod, double multiplier) {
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
        double trail = atr * multiplier;

        Position pos = ctx.position();
        double price = ctx.currentPrice();
        int lookback = Math.min(200, i);
        int from = Math.max(0, i - lookback);
        double extreme = pos.isLong()
                ? Indicators.highest(bars, from, i + 1)
                : Indicators.lowest(bars, from, i + 1);

        if (pos.isLong() && price <= extreme - trail) return Signal.SELL;
        if (!pos.isLong() && price >= extreme + trail) return Signal.COVER;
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
