package backtest.rule.pattern;

import backtest.engine.Bar;
import backtest.engine.Signal;
import backtest.engine.StrategyContext;
import backtest.engine.rule.EntryRule;

import java.util.ArrayList;
import java.util.List;

/**
 * 상승 페넌트(Bull Pennant) 진입 규칙.
 * <p>
 * 정의(휴리스틱):
 * - 짧은 기간(poleMaxBars는 없고 poleMinGainPct만 제공) 내 강한 상승(깃대) 이후
 * - pennantMinBars~pennantMaxBars 구간에서 고점은 낮아지고 저점은 높아지는 수렴(convergenceRatio)
 * - 현재 종가가 페넌트 상단(최근 pivot high들) 돌파 시 BUY
 */
public class BullPennantEntryRule implements EntryRule {
    private final double poleMinGainPct;
    private final int pennantMinBars;
    private final int pennantMaxBars;
    private final double convergenceRatio;

    public BullPennantEntryRule(double poleMinGainPct, int pennantMinBars, int pennantMaxBars, double convergenceRatio) {
        this.poleMinGainPct = poleMinGainPct;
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

        // 깃대: pennantStart 이전 10봉에서 상승이 충분한지 확인
        int poleEnd = pennantStart;
        int poleStart = Math.max(0, poleEnd - 10);
        double poleLow = PatternUtil.lowestLow(bars, poleStart, poleEnd);
        double poleHigh = PatternUtil.highestHigh(bars, poleStart, poleEnd);
        if (poleLow <= 0) return Signal.HOLD;
        if ((poleHigh - poleLow) / poleLow * 100.0 < poleMinGainPct) return Signal.HOLD;

        // 페넌트 수렴: 범위(width)가 줄어드는지 확인
        int mid = (pennantStart + pennantEnd) / 2;
        double w1 = PatternUtil.highestHigh(bars, pennantStart, mid) - PatternUtil.lowestLow(bars, pennantStart, mid);
        double w2 = PatternUtil.highestHigh(bars, mid, pennantEnd) - PatternUtil.lowestLow(bars, mid, pennantEnd);
        if (w1 <= 0) return Signal.HOLD;
        double ratio = w2 / w1;
        if (ratio > convergenceRatio) return Signal.HOLD;

        // 상단 돌파: pennant 구간 pivot high의 최대치 기준
        List<Integer> pivH = new ArrayList<>();
        int w = 2;
        for (int i = pennantStart + w; i <= pennantEnd - w; i++) {
            if (PatternUtil.isPivotHigh(bars, i, w)) pivH.add(i);
        }
        double upper = pivH.isEmpty() ? PatternUtil.highestHigh(bars, pennantStart, pennantEnd)
                : pivH.stream().mapToDouble(i -> bars.get(i).high()).max().orElse(Double.NEGATIVE_INFINITY);

        return bars.get(cur).close() > upper ? Signal.BUY : Signal.HOLD;
    }
}

