package backtest.rule.pattern;

import backtest.engine.Bar;
import backtest.engine.Signal;
import backtest.engine.StrategyContext;
import backtest.engine.rule.ExitRule;

import java.util.List;

/**
 * 라운드 탑(Rounding Top) 청산 규칙.
 * <p>
 * 정의(휴리스틱):
 * - lookbackBars 구간에서 역 U자형을 근사: 중간 부근에서 최고점 형성, 이후 SMA 하락 전환
 * - 곡선 평활 기간(curveSmoothBars) SMA가 최근 하락(현재 SMA < 과거 SMA)
 * - 현재 종가가 구간 최저가를 breakdownConfirmPct 이상 하향 이탈하면 SELL
 */
public class RoundingTopExitRule implements ExitRule {
    private final int lookbackBars;
    private final int curveSmoothBars;
    private final double maxDeviationPct;
    private final double breakdownConfirmPct;

    public RoundingTopExitRule(int lookbackBars, int curveSmoothBars, double maxDeviationPct, double breakdownConfirmPct) {
        this.lookbackBars = lookbackBars;
        this.curveSmoothBars = curveSmoothBars;
        this.maxDeviationPct = maxDeviationPct;
        this.breakdownConfirmPct = breakdownConfirmPct;
    }

    @Override
    public Signal evaluate(StrategyContext ctx) {
        List<Bar> bars = ctx.visibleBars();
        int cur = ctx.currentIndex();
        if (bars.size() < lookbackBars || cur < lookbackBars) return Signal.HOLD;

        int from = Math.max(0, cur - lookbackBars);
        int to = cur - 1;
        int mid = (from + to) / 2;

        double wholeHigh = PatternUtil.highestHigh(bars, from, to);
        double midHigh = PatternUtil.highestHigh(bars, Math.max(from, mid - lookbackBars / 6), Math.min(to, mid + lookbackBars / 6));
        if (wholeHigh <= 0) return Signal.HOLD;
        double devPct = Math.abs(midHigh - wholeHigh) / wholeHigh * 100.0;
        if (devPct > Math.max(0.1, maxDeviationPct)) return Signal.HOLD;

        double smaNow = PatternUtil.smaClose(bars, to, curveSmoothBars);
        double smaPast = PatternUtil.smaClose(bars, Math.max(from, to - curveSmoothBars), curveSmoothBars);
        if (Double.isNaN(smaNow) || Double.isNaN(smaPast)) return Signal.HOLD;
        if (smaNow >= smaPast) return Signal.HOLD;

        double support = PatternUtil.lowestLow(bars, from, to);
        double confirm = support * (1.0 - breakdownConfirmPct / 100.0);
        return bars.get(cur).close() <= confirm ? Signal.SELL : Signal.HOLD;
    }
}

