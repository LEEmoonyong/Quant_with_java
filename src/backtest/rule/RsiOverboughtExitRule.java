package backtest.rule;

import backtest.engine.*;
import backtest.engine.indicator.IndicatorService;
import backtest.engine.rule.ExitRule;

import java.util.List;

/**
 * RSI 과매수 청산 규칙.
 * RSI가 overbought 이상이면 SELL.
 */
public class RsiOverboughtExitRule implements ExitRule {

    private final int rsiPeriod;
    private final double overboughtThreshold;

    public RsiOverboughtExitRule(int rsiPeriod, double overbought) {
        this.rsiPeriod = rsiPeriod;
        this.overboughtThreshold = overbought;
    }

    public RsiOverboughtExitRule(double overbought) {
        this(14, overbought);
    }

    @Override
    public Signal evaluate(StrategyContext ctx) {
        List<Bar> bars = ctx.bars();
        int i = ctx.currentIndex();
        if (i < rsiPeriod + 2) return Signal.HOLD;

        double rsi = rsiAt(ctx, bars, i);
        return rsi >= overboughtThreshold ? Signal.SELL : Signal.HOLD;
    }

    private double rsiAt(StrategyContext ctx, List<Bar> bars, int index) {
        var svc = ctx.indicatorService();
        if (svc != null && index >= 0 && index < bars.size()) {
            return svc.rsiAt(bars, rsiPeriod, index);
        }
        return Indicators.rsi(bars, 0, index + 1, rsiPeriod);
    }
}
