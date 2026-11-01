package backtest.rule.pattern;

import backtest.engine.Bar;
import backtest.engine.Signal;
import backtest.engine.StrategyContext;
import backtest.engine.rule.ExitRule;

import java.util.List;

/**
 * 브로드닝 탑(Broadening Top) 청산 규칙.
 * <p>
 * 정의(휴리스틱):
 * - lookbackBars 구간에서 변동폭이 확대(확장): 후반 폭 / 전반 폭 >= expansionRatio
 * - 상승 추세 이후(간단히: 후반 고점이 전반 고점보다 높음)
 * - 현재 종가가 최근 구간 저점(lowest low)을 breakdownConfirmPct 이상 하향 이탈하면 SELL
 */
public class BroadeningTopExitRule implements ExitRule {
    private final int lookbackBars;
    private final int minTouches;
    private final double expansionRatio;
    private final double breakdownConfirmPct;

    public BroadeningTopExitRule(int lookbackBars, int minTouches, double expansionRatio, double breakdownConfirmPct) {
        this.lookbackBars = lookbackBars;
        this.minTouches = minTouches;
        this.expansionRatio = expansionRatio;
        this.breakdownConfirmPct = breakdownConfirmPct;
    }

    @Override
    public Signal evaluate(StrategyContext ctx) {
        List<Bar> bars = ctx.visibleBars();
        int cur = ctx.currentIndex();
        if (bars.size() < lookbackBars || cur < lookbackBars) return Signal.HOLD;

        int from = Math.max(0, cur - lookbackBars);
        int to = cur - 1;
        int mid = (from + to) / 2;

        double hi1 = PatternUtil.highestHigh(bars, from, mid);
        double lo1 = PatternUtil.lowestLow(bars, from, mid);
        double hi2 = PatternUtil.highestHigh(bars, mid, to);
        double lo2 = PatternUtil.lowestLow(bars, mid, to);
        double w1 = hi1 - lo1;
        double w2 = hi2 - lo2;
        if (w1 <= 0) return Signal.HOLD;
        if (w2 / w1 < expansionRatio) return Signal.HOLD;
        if (hi2 <= hi1) return Signal.HOLD;

        // 터치수는 pivot 개수로 근사
        int piv = 0;
        int w = 2;
        for (int i = from + w; i <= to - w; i++) {
            if (PatternUtil.isPivotHigh(bars, i, w)) piv++;
            if (PatternUtil.isPivotLow(bars, i, w)) piv++;
        }
        if (piv < minTouches) return Signal.HOLD;

        double support = PatternUtil.lowestLow(bars, from, to);
        double confirm = support * (1.0 - breakdownConfirmPct / 100.0);
        return bars.get(cur).close() <= confirm ? Signal.SELL : Signal.HOLD;
    }
}

