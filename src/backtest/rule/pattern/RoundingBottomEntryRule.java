package backtest.rule.pattern;

import backtest.engine.Bar;
import backtest.engine.Signal;
import backtest.engine.StrategyContext;
import backtest.engine.rule.EntryRule;

import java.util.List;

/**
 * 라운딩 바텀(Rounding Bottom) 진입 규칙.
 * <p>
 * 정의(휴리스틱):
 * - lookbackBars 구간에서 U자형을 근사: 중간 부근에서 최저점 형성, 이후 종가 SMA가 상승 전환
 * - 곡선 평활 기간(curveSmoothBars) SMA가 최근 상승(현재 SMA > 과거 SMA)
 * - 현재 종가가 구간 최고가를 breakoutConfirmPct 이상 상향 돌파하면 BUY
 * <p>
 * 정확한 곡선 피팅 대신, "중간 최저점 + SMA 상승"으로 단순화한다.
 */
public class RoundingBottomEntryRule implements EntryRule {
    private final int lookbackBars;
    private final int curveSmoothBars;
    private final double maxDeviationPct;
    private final double breakoutConfirmPct;

    public RoundingBottomEntryRule(int lookbackBars, int curveSmoothBars, double maxDeviationPct, double breakoutConfirmPct) {
        this.lookbackBars = lookbackBars;
        this.curveSmoothBars = curveSmoothBars;
        this.maxDeviationPct = maxDeviationPct;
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

        // 중간 저점 확인: 중간 구간 최저가가 전체 최저가에 가까워야(U자형 근사)
        double wholeLow = PatternUtil.lowestLow(bars, from, to);
        double midLow = PatternUtil.lowestLow(bars, Math.max(from, mid - lookbackBars / 6), Math.min(to, mid + lookbackBars / 6));
        if (wholeLow <= 0) return Signal.HOLD;
        double devPct = Math.abs(midLow - wholeLow) / wholeLow * 100.0;
        if (devPct > Math.max(0.1, maxDeviationPct)) return Signal.HOLD;

        // SMA 상승 전환
        double smaNow = PatternUtil.smaClose(bars, to, curveSmoothBars);
        double smaPast = PatternUtil.smaClose(bars, Math.max(from, to - curveSmoothBars), curveSmoothBars);
        if (Double.isNaN(smaNow) || Double.isNaN(smaPast)) return Signal.HOLD;
        if (smaNow <= smaPast) return Signal.HOLD;

        double upper = PatternUtil.highestHigh(bars, from, to);
        double confirm = upper * (1.0 + breakoutConfirmPct / 100.0);
        return bars.get(cur).close() >= confirm ? Signal.BUY : Signal.HOLD;
    }
}

