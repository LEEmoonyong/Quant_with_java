package backtest.rule.pattern;

import backtest.engine.Bar;
import backtest.engine.Signal;
import backtest.engine.StrategyContext;
import backtest.engine.rule.ExitRule;

import java.util.ArrayList;
import java.util.List;

/**
 * 하락 삼각형(Descending Triangle) 청산 규칙.
 * <p>
 * 정의(휴리스틱):
 * - 하단 지지선이 거의 수평(flatTolerancePct)
 * - 상단 고점이 점진적으로 하락
 * - 현재 종가가 지지선을 breakdownConfirmPct 이상 하향 이탈하면 SELL
 */
public class DescendingTriangleExitRule implements ExitRule {
    private final int lookbackBars;
    private final int minTouches;
    private final double flatTolerancePct;
    private final double breakdownConfirmPct;

    public DescendingTriangleExitRule(int lookbackBars, int minTouches, double flatTolerancePct, double breakdownConfirmPct) {
        this.lookbackBars = lookbackBars;
        this.minTouches = minTouches;
        this.flatTolerancePct = flatTolerancePct;
        this.breakdownConfirmPct = breakdownConfirmPct;
    }

    @Override
    public Signal evaluate(StrategyContext ctx) {
        List<Bar> bars = ctx.visibleBars();
        int cur = ctx.currentIndex();
        if (bars.size() < lookbackBars || cur < lookbackBars) return Signal.HOLD;

        int from = Math.max(0, cur - lookbackBars);
        int to = cur - 1;
        int w = 2;
        List<Integer> lows = new ArrayList<>();
        List<Integer> highs = new ArrayList<>();
        for (int i = from + w; i <= to - w; i++) {
            if (PatternUtil.isPivotLow(bars, i, w)) lows.add(i);
            if (PatternUtil.isPivotHigh(bars, i, w)) highs.add(i);
        }
        if (lows.size() < minTouches || highs.size() < Math.max(2, minTouches - 1)) return Signal.HOLD;

        double ref = bars.get(lows.get(lows.size() - 1)).low();
        int touch = 0;
        double max = Double.NEGATIVE_INFINITY;
        double min = Double.POSITIVE_INFINITY;
        for (int idx : lows) {
            double v = bars.get(idx).low();
            max = Math.max(max, v);
            min = Math.min(min, v);
            if (Math.abs(v - ref) / ref * 100.0 <= flatTolerancePct) touch++;
        }
        if (touch < minTouches) return Signal.HOLD;
        if ((max - min) / ref * 100.0 > flatTolerancePct * 2.0) return Signal.HOLD;

        // lower highs 확인
        int down = 0;
        for (int i = 1; i < highs.size(); i++) {
            if (bars.get(highs.get(i)).high() < bars.get(highs.get(i - 1)).high()) down++;
        }
        if (down < 1) return Signal.HOLD;

        double support = min;
        double confirm = support * (1.0 - breakdownConfirmPct / 100.0);
        return bars.get(cur).close() <= confirm ? Signal.SELL : Signal.HOLD;
    }
}

