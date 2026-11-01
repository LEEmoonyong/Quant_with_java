package backtest.rule.pattern;

import backtest.engine.Bar;
import backtest.engine.Signal;
import backtest.engine.StrategyContext;
import backtest.engine.rule.EntryRule;

import java.util.ArrayList;
import java.util.List;

/**
 * 상승 삼각형(Ascending Triangle) 진입 규칙.
 * <p>
 * 정의(휴리스틱):
 * - 상단 저항선이 "거의 수평"(피벗 고점들이 tolerance% 이내로 모임)
 * - 하단은 점진적으로 상승(피벗 저점이 상승)
 * - 현재 종가가 저항선을 breakoutConfirmPct 이상 상향 돌파하면 BUY
 */
public class AscendingTriangleEntryRule implements EntryRule {
    private final int lookbackBars;
    private final int minTouches;
    private final double flatTolerancePct;
    private final double breakoutConfirmPct;

    public AscendingTriangleEntryRule(int lookbackBars, int minTouches, double flatTolerancePct, double breakoutConfirmPct) {
        this.lookbackBars = lookbackBars;
        this.minTouches = minTouches;
        this.flatTolerancePct = flatTolerancePct;
        this.breakoutConfirmPct = breakoutConfirmPct;
    }

    @Override
    public Signal evaluate(StrategyContext ctx) {
        List<Bar> bars = ctx.visibleBars();
        int cur = ctx.currentIndex();
        if (bars.size() < lookbackBars || cur < lookbackBars) return Signal.HOLD;

        int from = Math.max(0, cur - lookbackBars);
        int to = cur - 1;
        if (to - from < 10) return Signal.HOLD;

        int w = 2;
        List<Integer> highs = new ArrayList<>();
        List<Integer> lows = new ArrayList<>();
        for (int i = from + w; i <= to - w; i++) {
            if (PatternUtil.isPivotHigh(bars, i, w)) highs.add(i);
            if (PatternUtil.isPivotLow(bars, i, w)) lows.add(i);
        }
        if (highs.size() < minTouches || lows.size() < Math.max(2, minTouches - 1)) return Signal.HOLD;

        // 저항선: pivot high들의 중앙값 근처로 "평평"해야 함
        double ref = bars.get(highs.get(highs.size() - 1)).high();
        int touch = 0;
        double max = Double.NEGATIVE_INFINITY;
        double min = Double.POSITIVE_INFINITY;
        for (int idx : highs) {
            double h = bars.get(idx).high();
            max = Math.max(max, h);
            min = Math.min(min, h);
            if (Math.abs(h - ref) / ref * 100.0 <= flatTolerancePct) touch++;
        }
        if (touch < minTouches) return Signal.HOLD;
        if ((max - min) / ref * 100.0 > flatTolerancePct * 2.0) return Signal.HOLD;

        // 상승 저점 확인(마지막 2~3개가 상승)
        int cnt = 0;
        for (int i = 1; i < lows.size(); i++) {
            double prev = bars.get(lows.get(i - 1)).low();
            double curLow = bars.get(lows.get(i)).low();
            if (curLow > prev) cnt++;
        }
        if (cnt < 1) return Signal.HOLD;

        double resistance = max;
        double confirm = resistance * (1.0 + breakoutConfirmPct / 100.0);
        return bars.get(cur).close() >= confirm ? Signal.BUY : Signal.HOLD;
    }
}

