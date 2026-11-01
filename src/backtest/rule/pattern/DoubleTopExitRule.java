package backtest.rule.pattern;

import backtest.engine.Bar;
import backtest.engine.Signal;
import backtest.engine.StrategyContext;
import backtest.engine.rule.ExitRule;

import java.util.ArrayList;
import java.util.List;

/**
 * 쌍봉(Double Top) 청산 규칙.
 * <p>
 * 정의(휴리스틱):
 * - lookbackBars 구간에서 pivot high 2개를 찾고, 두 고점이 topTolerancePct 이내로 유사
 * - 두 고점 사이 간격이 minBarsBetween 이상
 * - 넥라인(두 고점 사이 최저가)을 현재 종가가 neckLineBreakConfirm% 이상 하향 이탈하면 SELL
 */
public class DoubleTopExitRule implements ExitRule {
    private final int lookbackBars;
    private final double topTolerancePct;
    private final int minBarsBetween;
    private final double neckLineBreakConfirm;

    public DoubleTopExitRule(int lookbackBars, double topTolerancePct, int minBarsBetween, double neckLineBreakConfirm) {
        this.lookbackBars = lookbackBars;
        this.topTolerancePct = topTolerancePct;
        this.minBarsBetween = minBarsBetween;
        this.neckLineBreakConfirm = neckLineBreakConfirm;
    }

    @Override
    public Signal evaluate(StrategyContext ctx) {
        List<Bar> bars = ctx.visibleBars();
        int cur = ctx.currentIndex();
        if (bars.size() < lookbackBars || cur < lookbackBars) return Signal.HOLD;

        int from = Math.max(0, cur - lookbackBars);
        int to = cur - 1;

        List<Integer> pivH = new ArrayList<>();
        int w = 2;
        for (int i = from + w; i <= to - w; i++) {
            if (PatternUtil.isPivotHigh(bars, i, w)) pivH.add(i);
        }
        if (pivH.size() < 2) return Signal.HOLD;

        int t2 = pivH.get(pivH.size() - 1);
        int t1 = pivH.get(pivH.size() - 2);
        if (t2 - t1 < minBarsBetween) return Signal.HOLD;

        double h1 = bars.get(t1).high();
        double h2 = bars.get(t2).high();
        if (h1 <= 0) return Signal.HOLD;
        if (Math.abs(h1 - h2) / h1 * 100.0 > topTolerancePct) return Signal.HOLD;

        double neckline = PatternUtil.lowestLow(bars, t1, t2);
        double confirm = neckline * (1.0 - neckLineBreakConfirm / 100.0);
        return bars.get(cur).close() <= confirm ? Signal.SELL : Signal.HOLD;
    }
}

