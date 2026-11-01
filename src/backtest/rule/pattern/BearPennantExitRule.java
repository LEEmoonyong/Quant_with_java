package backtest.rule.pattern;

import backtest.engine.Bar;
import backtest.engine.Signal;
import backtest.engine.StrategyContext;
import backtest.engine.rule.ExitRule;

import java.util.ArrayList;
import java.util.List;

/**
 * 하락 페넌트(Bear Pennant) 청산 규칙.
 * <p>
 * 정의(휴리스틱):
 * - pennantStart 이전 짧은 구간에서 충분한 하락(깃대)
 * - pennant 구간에서 변동폭이 수렴(convergenceRatio)
 * - 현재 종가가 페넌트 하단(lowest low) 하향 이탈 시 SELL
 */
public class BearPennantExitRule implements ExitRule {
    private final double poleMinDropPct;
    private final int pennantMinBars;
    private final int pennantMaxBars;
    private final double convergenceRatio;

    public BearPennantExitRule(double poleMinDropPct, int pennantMinBars, int pennantMaxBars, double convergenceRatio) {
        this.poleMinDropPct = poleMinDropPct;
        this.pennantMinBars = pennantMinBars;
        this.pennantMaxBars = pennantMaxBars;
        this.convergenceRatio = convergenceRatio;
    }

    @Override
    public Signal evaluate(StrategyContext ctx) {
        List<Bar> bars = ctx.visibleBars();
        int cur = ctx.currentIndex();
        if (cur < pennantMaxBars + 15) return Signal.HOLD;

        int pennantEnd = cur - 1;
        int pennantStart = Math.max(0, pennantEnd - pennantMaxBars);
        if (pennantEnd - pennantStart + 1 < pennantMinBars) return Signal.HOLD;

        int poleEnd = pennantStart;
        int poleStart = Math.max(0, poleEnd - 10);
        double poleHigh = PatternUtil.highestHigh(bars, poleStart, poleEnd);
        double poleLow = PatternUtil.lowestLow(bars, poleStart, poleEnd);
        if (poleHigh <= 0) return Signal.HOLD;
        if ((poleHigh - poleLow) / poleHigh * 100.0 < poleMinDropPct) return Signal.HOLD;

        int mid = (pennantStart + pennantEnd) / 2;
        double w1 = PatternUtil.highestHigh(bars, pennantStart, mid) - PatternUtil.lowestLow(bars, pennantStart, mid);
        double w2 = PatternUtil.highestHigh(bars, mid, pennantEnd) - PatternUtil.lowestLow(bars, mid, pennantEnd);
        if (w1 <= 0) return Signal.HOLD;
        if (w2 / w1 > convergenceRatio) return Signal.HOLD;

        // 하단 이탈: pivot low 기반으로 조금 더 보수적으로
        List<Integer> pivL = new ArrayList<>();
        int w = 2;
        for (int i = pennantStart + w; i <= pennantEnd - w; i++) {
            if (PatternUtil.isPivotLow(bars, i, w)) pivL.add(i);
        }
        double lower = pivL.isEmpty() ? PatternUtil.lowestLow(bars, pennantStart, pennantEnd)
                : pivL.stream().mapToDouble(i -> bars.get(i).low()).min().orElse(Double.POSITIVE_INFINITY);

        return bars.get(cur).close() < lower ? Signal.SELL : Signal.HOLD;
    }
}

