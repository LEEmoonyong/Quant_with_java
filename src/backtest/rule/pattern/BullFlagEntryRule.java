package backtest.rule.pattern;

import backtest.engine.Bar;
import backtest.engine.Signal;
import backtest.engine.StrategyContext;
import backtest.engine.rule.EntryRule;

import java.util.List;

/**
 * 상승 플래그(Bull Flag) 진입 규칙.
 * <p>
 * 정의(휴리스틱):
 * - 짧은 기간(poleMaxBars) 동안 종가 기준 최소 poleMinGainPct 이상 상승(깃대)
 * - 이후 flagMaxBars 동안 되돌림이 flagMaxRetracePct 이내(깃발)
 * - 현재 종가가 깃발 구간 최고가를 breakoutConfirmPct(여기서는 poleMinGainPct가 아니라 flagMaxRetracePct와 별개) 없이
 *   단순 돌파하면 BUY (보수적으로는 직전 flag high 상향 돌파)
 * <p>
 * 참고: 파라미터 명세에 breakoutConfirmPct가 없으므로, 돌파는 "직전 flag 구간 high 상향"으로 처리한다.
 */
public class BullFlagEntryRule implements EntryRule {
    private final double poleMinGainPct;
    private final int poleMaxBars;
    private final int flagMaxBars;
    private final double flagMaxRetracePct;

    public BullFlagEntryRule(double poleMinGainPct, int poleMaxBars, int flagMaxBars, double flagMaxRetracePct) {
        this.poleMinGainPct = poleMinGainPct;
        this.poleMaxBars = poleMaxBars;
        this.flagMaxBars = flagMaxBars;
        this.flagMaxRetracePct = flagMaxRetracePct;
    }

    @Override
    public Signal evaluate(StrategyContext ctx) {
        List<Bar> bars = ctx.visibleBars();
        int cur = ctx.currentIndex();
        int need = poleMaxBars + flagMaxBars + 3;
        if (cur < need) return Signal.HOLD;

        int flagEnd = cur - 1;
        int flagStart = Math.max(0, flagEnd - flagMaxBars);
        int poleEnd = flagStart;
        int poleStart = Math.max(0, poleEnd - poleMaxBars);
        if (poleEnd - poleStart < 3 || flagEnd - flagStart < 3) return Signal.HOLD;

        double poleLow = PatternUtil.lowestLow(bars, poleStart, poleEnd);
        double poleHigh = PatternUtil.highestHigh(bars, poleStart, poleEnd);
        if (poleLow <= 0) return Signal.HOLD;
        double gainPct = (poleHigh - poleLow) / poleLow * 100.0;
        if (gainPct < poleMinGainPct) return Signal.HOLD;

        double flagLow = PatternUtil.lowestLow(bars, flagStart, flagEnd);
        double retracePct = (poleHigh - flagLow) / poleHigh * 100.0;
        if (retracePct > flagMaxRetracePct) return Signal.HOLD;

        double flagHigh = PatternUtil.highestHigh(bars, flagStart, flagEnd);
        return bars.get(cur).close() > flagHigh ? Signal.BUY : Signal.HOLD;
    }
}

