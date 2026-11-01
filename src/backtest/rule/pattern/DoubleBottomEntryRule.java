package backtest.rule.pattern;

import backtest.engine.Bar;
import backtest.engine.Signal;
import backtest.engine.StrategyContext;
import backtest.engine.rule.EntryRule;

import java.util.ArrayList;
import java.util.List;

/**
 * 쌍바닥(Double Bottom) 진입 규칙.
 * <p>
 * 정의(휴리스틱):
 * - lookbackBars 구간에서 pivot low 2개를 찾고, 두 저점이 bottomTolerancePct 이내로 유사
 * - 두 저점 사이 간격이 minBarsBetween 이상
 * - 두 저점 사이의 고점(넥라인)을 현재 종가가 neckLineBreakConfirm% 이상 돌파하면 BUY
 */
public class DoubleBottomEntryRule implements EntryRule {
    private final int lookbackBars;
    private final double bottomTolerancePct;
    private final int minBarsBetween;
    private final double neckLineBreakConfirm;

    public DoubleBottomEntryRule(int lookbackBars, double bottomTolerancePct, int minBarsBetween, double neckLineBreakConfirm) {
        this.lookbackBars = lookbackBars;
        this.bottomTolerancePct = bottomTolerancePct;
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

        List<Integer> pivL = new ArrayList<>();
        int w = 2;
        for (int i = from + w; i <= to - w; i++) {
            if (PatternUtil.isPivotLow(bars, i, w)) pivL.add(i);
        }
        if (pivL.size() < 2) return Signal.HOLD;

        // 가장 최근 pivot low 2개 사용
        int b2 = pivL.get(pivL.size() - 1);
        int b1 = pivL.get(pivL.size() - 2);
        if (b2 - b1 < minBarsBetween) return Signal.HOLD;

        double low1 = bars.get(b1).low();
        double low2 = bars.get(b2).low();
        if (low1 <= 0) return Signal.HOLD;
        double diffPct = Math.abs(low1 - low2) / low1 * 100.0;
        if (diffPct > bottomTolerancePct) return Signal.HOLD;

        double neckline = PatternUtil.highestHigh(bars, b1, b2);
        double confirm = neckline * (1.0 + neckLineBreakConfirm / 100.0);
        return bars.get(cur).close() >= confirm ? Signal.BUY : Signal.HOLD;
    }
}

