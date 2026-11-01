package backtest.rule.pattern;

import backtest.engine.Bar;
import backtest.engine.Signal;
import backtest.engine.StrategyContext;
import backtest.engine.rule.ExitRule;

import java.util.ArrayList;
import java.util.List;

/**
 * 헤드앤숄더(Head and Shoulders) 청산 규칙.
 * <p>
 * 정의(휴리스틱):
 * - lookbackBars 구간에서 pivot high 3개(좌어깨/머리/우어깨)를 찾음
 * - 머리 고점이 어깨들보다 headHeightMinPct 이상 더 높음
 * - 좌/우 어깨의 고점이 shoulderTolerancePct 이내로 유사
 * - 넥라인(좌어깨~우어깨 사이 최저가)을 현재 종가가 neckLineBreakConfirm% 이상 하향 이탈하면 SELL
 */
public class HeadAndShouldersExitRule implements ExitRule {
    private final int lookbackBars;
    private final double shoulderTolerancePct;
    private final double headHeightMinPct;
    private final double neckLineBreakConfirm;

    public HeadAndShouldersExitRule(int lookbackBars, double shoulderTolerancePct, double headHeightMinPct, double neckLineBreakConfirm) {
        this.lookbackBars = lookbackBars;
        this.shoulderTolerancePct = shoulderTolerancePct;
        this.headHeightMinPct = headHeightMinPct;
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
        if (pivH.size() < 3) return Signal.HOLD;

        int rs = pivH.get(pivH.size() - 1);
        int head = pivH.get(pivH.size() - 2);
        int ls = pivH.get(pivH.size() - 3);
        if (!(ls < head && head < rs)) return Signal.HOLD;

        double lsHigh = bars.get(ls).high();
        double headHigh = bars.get(head).high();
        double rsHigh = bars.get(rs).high();
        if (lsHigh <= 0 || rsHigh <= 0) return Signal.HOLD;

        double shoulderDiffPct = Math.abs(lsHigh - rsHigh) / lsHigh * 100.0;
        if (shoulderDiffPct > shoulderTolerancePct) return Signal.HOLD;

        double shoulderAvg = (lsHigh + rsHigh) / 2.0;
        if (shoulderAvg <= 0) return Signal.HOLD;
        double headHeightPct = (headHigh - shoulderAvg) / shoulderAvg * 100.0;
        if (headHeightPct < headHeightMinPct) return Signal.HOLD;

        double neckline = PatternUtil.lowestLow(bars, ls, rs);
        double confirm = neckline * (1.0 - neckLineBreakConfirm / 100.0);
        return bars.get(cur).close() <= confirm ? Signal.SELL : Signal.HOLD;
    }
}

