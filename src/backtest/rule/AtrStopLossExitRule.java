package backtest.rule;

import backtest.engine.*;
import backtest.engine.indicator.IndicatorService;
import backtest.engine.rule.ExitRule;

import java.util.List;

/**
 * ATR 기반 손절 청산 규칙.
 * 진입가 대비 ATR * multiplier 이상 하락(롱) 또는 상승(숏) 시 청산.
 */
public class AtrStopLossExitRule implements ExitRule {

    private final int atrPeriod;
    private final double atrMultiplier;

    public AtrStopLossExitRule(int atrPeriod, double atrMultiplier) {
        if (atrPeriod < 2) throw new IllegalArgumentException("atrPeriod는 2 이상이어야 합니다.");
        if (atrMultiplier <= 0) throw new IllegalArgumentException("atrMultiplier는 0보다 커야 합니다.");
        this.atrPeriod = atrPeriod;
        this.atrMultiplier = atrMultiplier;
    }

    public AtrStopLossExitRule(double atrMultiplier) {
        this(14, atrMultiplier);
    }

    @Override
    public Signal evaluate(StrategyContext ctx) {
        if (!ctx.hasPosition()) return Signal.HOLD;

        Position pos = ctx.position();
        List<Bar> bars = ctx.bars();
        int i = ctx.currentIndex();
        if (i < atrPeriod) return Signal.HOLD;

        double atr = atrAt(ctx, bars, i);
        if (atr <= 0) return Signal.HOLD;

        double entryPrice = pos.getEntryPrice();
        double currentPrice = ctx.currentPrice();
        double threshold = atr * atrMultiplier;

        if (pos.isLong()) {
            if (entryPrice - currentPrice >= threshold) return Signal.SELL;
        } else {
            if (currentPrice - entryPrice >= threshold) return Signal.COVER;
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
