package backtest.rule.pattern;

import backtest.engine.Bar;
import backtest.engine.Signal;
import backtest.engine.StrategyContext;
import backtest.engine.rule.EntryRule;

import java.util.ArrayList;
import java.util.List;

/**
 * 삼중바닥(Triple Bottom) 진입 규칙.
 * <p>
 * 정의(휴리스틱):
 * - lookbackBars 구간에서 pivot low 3개를 찾고, 세 저점이 bottomTolerancePct 이내로 유사
 * - 인접 저점 간 간격이 minBarsBetween 이상
 * - (첫 저점~마지막 저점) 사이 최고가(넥라인)를 현재 종가가 neckLineBreakConfirm% 이상 돌파하면 BUY
 */
public class TripleBottomEntryRule implements EntryRule {
    private final int lookbackBars;
    private final double bottomTolerancePct;
    private final int minBarsBetween;
    private final double neckLineBreakConfirm;

    public TripleBottomEntryRule(int lookbackBars, double bottomTolerancePct, int minBarsBetween, double neckLineBreakConfirm) {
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
        if (pivL.size() < 3) return Signal.HOLD;

        int b3 = pivL.get(pivL.size() - 1);
        int b2 = pivL.get(pivL.size() - 2);
        int b1 = pivL.get(pivL.size() - 3);
        if (b2 - b1 < minBarsBetween || b3 - b2 < minBarsBetween) return Signal.HOLD;

        double low1 = bars.get(b1).low();
        double low2 = bars.get(b2).low();
        double low3 = bars.get(b3).low();
        if (low1 <= 0) return Signal.HOLD;

        double d12 = Math.abs(low1 - low2) / low1 * 100.0;
        double d13 = Math.abs(low1 - low3) / low1 * 100.0;
        if (d12 > bottomTolerancePct || d13 > bottomTolerancePct) return Signal.HOLD;

        double neckline = PatternUtil.highestHigh(bars, b1, b3);
        double confirm = neckline * (1.0 + neckLineBreakConfirm / 100.0);
        return bars.get(cur).close() >= confirm ? Signal.BUY : Signal.HOLD;
    }
}

