package backtest.rule;

import backtest.engine.*;
import backtest.engine.indicator.IndicatorService;
import backtest.engine.rule.Filter;
import backtest.strategy.MaCrossoverStrategy;

import java.util.List;

/**
 * 추세 필터: 가격이 N일 이동평균 위에 있을 때만 롱 진입 허용.
 */
public class AboveMaFilter implements Filter {

    private final int period;
    private final MaCrossoverStrategy.MaType maType;

    public AboveMaFilter(int period) {
        this(period, MaCrossoverStrategy.MaType.SMA);
    }

    public AboveMaFilter(int period, MaCrossoverStrategy.MaType maType) {
        if (period < 1) {
            throw new IllegalArgumentException("period는 1 이상이어야 합니다.");
        }
        this.period = period;
        this.maType = maType != null ? maType : MaCrossoverStrategy.MaType.SMA;
    }

    @Override
    public boolean allow(StrategyContext ctx) {
        List<Bar> bars = ctx.bars();
        int i = ctx.currentIndex();
        if (i < period - 1) return false;

        int from = Math.max(0, i - period + 1);
        int toExclusive = i + 1;
        double ma = ma(ctx, bars, from, toExclusive, period);
        return ctx.currentPrice() > ma;
    }

    private double ma(StrategyContext ctx, List<Bar> bars, int from, int toExclusive, int period) {
        var svc = ctx.indicatorService();
        if (maType == MaCrossoverStrategy.MaType.SMA && svc != null && toExclusive > 0 && toExclusive <= bars.size()) {
            return svc.smaAt(bars, period, toExclusive - 1);
        }
        if (maType == MaCrossoverStrategy.MaType.EMA && svc != null && toExclusive > 0 && toExclusive <= bars.size()) {
            return svc.emaAt(bars, period, toExclusive - 1);
        }
        return maType == MaCrossoverStrategy.MaType.EMA
                ? Indicators.ema(bars, from, toExclusive, period)
                : Indicators.sma(bars, from, toExclusive);
    }
}
