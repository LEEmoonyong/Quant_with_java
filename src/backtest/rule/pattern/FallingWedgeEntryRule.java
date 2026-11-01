package backtest.rule.pattern;

import backtest.engine.Bar;
import backtest.engine.Signal;
import backtest.engine.StrategyContext;
import backtest.engine.rule.EntryRule;

import java.util.List;

/**
 * 하락 쐐기(Falling Wedge) 진입 규칙 (반전형 상승).
 * <p>
 * 정의(휴리스틱):
 * - lookbackBars 구간에서 고점/저점 모두 하락 추세(우하향)
 * - 변동폭이 감소(수렴): 후반 폭 / 전반 폭 <= convergenceRatio
 * - 현재 종가가 최근 구간 고점(highestHigh)을 breakoutConfirmPct 이상 상향 돌파하면 BUY
 */
public class FallingWedgeEntryRule implements EntryRule {
    private final int lookbackBars;
    private final int minTouches;
    private final double convergenceRatio;
    private final double breakoutConfirmPct;

    public FallingWedgeEntryRule(int lookbackBars, int minTouches, double convergenceRatio, double breakoutConfirmPct) {
        this.lookbackBars = lookbackBars;
        this.minTouches = minTouches;
        this.convergenceRatio = convergenceRatio;
        this.breakoutConfirmPct = breakoutConfirmPct;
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
        double hi2 = PatternUtil.highestHigh(bars, mid, to);
        double lo1 = PatternUtil.lowestLow(bars, from, mid);
        double lo2 = PatternUtil.lowestLow(bars, mid, to);

        // 우하향
        if (!(hi2 < hi1 && lo2 < lo1)) return Signal.HOLD;

        double w1 = hi1 - lo1;
        double w2 = hi2 - lo2;
        if (w1 <= 0) return Signal.HOLD;
        if (w2 / w1 > convergenceRatio) return Signal.HOLD;

        // 터치수(간접): pivot 개수 체크
        int piv = 0;
        int w = 2;
        for (int i = from + w; i <= to - w; i++) {
            if (PatternUtil.isPivotHigh(bars, i, w)) piv++;
            if (PatternUtil.isPivotLow(bars, i, w)) piv++;
        }
        if (piv < minTouches) return Signal.HOLD;

        double upper = PatternUtil.highestHigh(bars, from, to);
        double confirm = upper * (1.0 + breakoutConfirmPct / 100.0);
        return bars.get(cur).close() >= confirm ? Signal.BUY : Signal.HOLD;
    }
}

