package backtest.rule;

import backtest.engine.*;
import backtest.engine.indicator.IndicatorService;
import backtest.engine.rule.EntryRule;

import java.util.List;

/**
 * RSI 과매도 반등 진입 규칙.
 * RSI가 oversold 이하였다가 위로 반등할 때 BUY.
 */
public class RsiOversoldEntryRule implements EntryRule {

    private final int rsiPeriod;
    private final double oversoldThreshold;
    private final double overboughtThreshold;
    private final boolean requireRebound;

    public RsiOversoldEntryRule(int rsiPeriod, double oversold, double overbought, boolean requireRebound) {
        this.rsiPeriod = rsiPeriod;
        this.oversoldThreshold = oversold;
        this.overboughtThreshold = overbought;
        this.requireRebound = requireRebound;
    }

    public RsiOversoldEntryRule(double oversold, double overbought) {
        this(14, oversold, overbought, true);
    }

    @Override
    public Signal evaluate(StrategyContext ctx) {
        List<Bar> bars = ctx.bars();
        int i = ctx.currentIndex();
        if (i < rsiPeriod + 2) return Signal.HOLD;

        double rsi = rsiAt(ctx, bars, i);
        double prevRsi = rsiAt(ctx, bars, i - 1);

        boolean inOversold = rsi <= oversoldThreshold;
        boolean wasInOversold = prevRsi <= oversoldThreshold;

        boolean buyCondition = requireRebound
                ? (wasInOversold && rsi > oversoldThreshold && rsi < overboughtThreshold)
                : inOversold;

        return buyCondition ? Signal.BUY : Signal.HOLD;
    }

    private double rsiAt(StrategyContext ctx, List<Bar> bars, int index) {
        var svc = ctx.indicatorService();
        if (svc != null && index >= 0 && index < bars.size()) {
            return svc.rsiAt(bars, rsiPeriod, index);
        }
        return Indicators.rsi(bars, 0, index + 1, rsiPeriod);
    }
}
