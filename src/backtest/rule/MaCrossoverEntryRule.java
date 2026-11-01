package backtest.rule;

import backtest.engine.*;
import backtest.engine.indicator.IndicatorService;
import backtest.engine.rule.EntryRule;
import backtest.strategy.MaCrossoverStrategy;

import java.util.List;

/**
 * MA 크로스오버 진입 규칙: 골든크로스 시 롱 진입.
 * IndicatorService 사용 시 캐시로 중복 계산 방지.
 */
public class MaCrossoverEntryRule implements EntryRule {

    private final int shortPeriod;
    private final int longPeriod;
    private final MaCrossoverStrategy.MaType maType;

    public MaCrossoverEntryRule(int shortPeriod, int longPeriod) {
        this(shortPeriod, longPeriod, MaCrossoverStrategy.MaType.SMA);
    }

    public MaCrossoverEntryRule(int shortPeriod, int longPeriod, MaCrossoverStrategy.MaType maType) {
        if (shortPeriod >= longPeriod) {
            throw new IllegalArgumentException("단기 기간은 장기 기간보다 작아야 합니다.");
        }
        this.shortPeriod = shortPeriod;
        this.longPeriod = longPeriod;
        this.maType = maType != null ? maType : MaCrossoverStrategy.MaType.SMA;
    }

    @Override
    public Signal evaluate(StrategyContext ctx) {
        List<Bar> bars = ctx.bars();
        int i = ctx.currentIndex();
        if (i < longPeriod + 1) return Signal.HOLD;

        double shortMa = ma(ctx, bars, i - shortPeriod, i, shortPeriod);
        double longMa = ma(ctx, bars, i - longPeriod, i, longPeriod);
        double prevShortMa = ma(ctx, bars, i - shortPeriod - 1, i - 1, shortPeriod);
        double prevLongMa = ma(ctx, bars, i - longPeriod - 1, i - 1, longPeriod);

        boolean goldenCross = prevShortMa <= prevLongMa && shortMa > longMa;
        return goldenCross ? Signal.BUY : Signal.HOLD;
    }

    private double ma(StrategyContext ctx, List<Bar> bars, int from, int to, int period) {
        var svc = ctx.indicatorService();
        if (maType == MaCrossoverStrategy.MaType.SMA && svc != null && to > 0 && to <= bars.size()) {
            return svc.smaAt(bars, period, to);
        }
        if (maType == MaCrossoverStrategy.MaType.EMA && svc != null && to > 0 && to <= bars.size()) {
            return svc.emaAt(bars, period, to - 1);
        }
        return maType == MaCrossoverStrategy.MaType.EMA
                ? Indicators.ema(bars, from, to, period)
                : Indicators.sma(bars, from, to);
    }
}
