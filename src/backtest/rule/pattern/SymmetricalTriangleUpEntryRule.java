package backtest.rule.pattern;

import backtest.engine.Bar;
import backtest.engine.Signal;
import backtest.engine.StrategyContext;
import backtest.engine.rule.EntryRule;

import java.util.List;

/**
 * 대칭 삼각 수렴(상방 돌파) 진입 규칙.
 * <p>
 * 정의(휴리스틱):
 * - lookbackBars 구간에서 변동폭이 점진적으로 감소(수렴)
 * - 최소 터치수(minTouches) 수준의 고점/저점 흔적이 존재(간접 체크)
 * - 현재 종가가 구간 상단(highest high)을 breakoutConfirmPct 이상 상향 돌파하면 BUY
 */
public class SymmetricalTriangleUpEntryRule implements EntryRule {
    private final int lookbackBars;
    private final int minTouches;
    private final double convergenceRatio;
    private final double breakoutConfirmPct;

    public SymmetricalTriangleUpEntryRule(int lookbackBars, int minTouches, double convergenceRatio, double breakoutConfirmPct) {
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

        double w1 = PatternUtil.highestHigh(bars, from, mid) - PatternUtil.lowestLow(bars, from, mid);
        double w2 = PatternUtil.highestHigh(bars, mid, to) - PatternUtil.lowestLow(bars, mid, to);
        if (w1 <= 0) return Signal.HOLD;
        if (w2 / w1 > convergenceRatio) return Signal.HOLD;

        // 터치수는 엄밀 추출 대신, pivot 개수로 근사
        int pivHigh = 0;
        int pivLow = 0;
        int w = 2;
        for (int i = from + w; i <= to - w; i++) {
            if (PatternUtil.isPivotHigh(bars, i, w)) pivHigh++;
            if (PatternUtil.isPivotLow(bars, i, w)) pivLow++;
        }
        if (pivHigh < Math.max(2, minTouches - 1) || pivLow < Math.max(2, minTouches - 1)) return Signal.HOLD;

        double upper = PatternUtil.highestHigh(bars, from, to);
        double confirm = upper * (1.0 + breakoutConfirmPct / 100.0);
        return bars.get(cur).close() >= confirm ? Signal.BUY : Signal.HOLD;
    }
}

