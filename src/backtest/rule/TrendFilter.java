package backtest.rule;

import backtest.engine.*;
import backtest.engine.rule.Filter;

import java.util.List;

/**
 * 추세 필터: 가격이 장기 이동평균 위에 있을 때만 롱 진입 허용.
 * 숏 전략에서는 반대로 가격이 MA 아래에 있을 때만 허용할 수 있다.
 */
public class TrendFilter implements Filter {

    private final int maPeriod;
    private final boolean requireAbove; // true = 롱용(가격 > MA), false = 숏용(가격 < MA)

    public TrendFilter(int maPeriod) {
        this(maPeriod, true);
    }

    public TrendFilter(int maPeriod, boolean requireAbove) {
        this.maPeriod = maPeriod;
        this.requireAbove = requireAbove;
    }

    @Override
    public boolean allow(StrategyContext ctx) {
        List<Bar> bars = ctx.bars();
        int i = ctx.currentIndex();
        if (i < maPeriod) return false;

        double ma;
        var svc = ctx.indicatorService();
        if (svc != null) {
            ma = svc.smaAt(bars, maPeriod, i);
        } else {
            ma = Indicators.sma(bars, i - maPeriod, i);
        }
        double price = ctx.currentPrice();
        return requireAbove ? price > ma : price < ma;
    }
}
