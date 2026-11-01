package backtest.rule.pattern;

import backtest.engine.Bar;
import backtest.engine.Signal;
import backtest.engine.StrategyContext;
import backtest.engine.rule.ExitRule;

import java.util.List;

/**
 * 하락 플래그(Bear Flag) 청산 규칙.
 * <p>
 * 정의(휴리스틱):
 * - 짧은 기간(poleMaxBars) 동안 최소 poleMinDropPct 이상 하락(깃대)
 * - 이후 flagMaxBars 동안 반등이 flagMaxBouncePct 이내(깃발)
 * - 현재 종가가 깃발 구간 최저가를 하향 돌파하면 SELL
 */
public class BearFlagExitRule implements ExitRule {
    private final double poleMinDropPct;
    private final int poleMaxBars;
    private final int flagMaxBars;
    private final double flagMaxBouncePct;

    public BearFlagExitRule(double poleMinDropPct, int poleMaxBars, int flagMaxBars, double flagMaxBouncePct) {
        this.poleMinDropPct = poleMinDropPct;
        this.poleMaxBars = poleMaxBars;
        this.flagMaxBars = flagMaxBars;
        this.flagMaxBouncePct = flagMaxBouncePct;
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

        double poleHigh = PatternUtil.highestHigh(bars, poleStart, poleEnd);
        double poleLow = PatternUtil.lowestLow(bars, poleStart, poleEnd);
        if (poleHigh <= 0) return Signal.HOLD;
        double dropPct = (poleHigh - poleLow) / poleHigh * 100.0;
        if (dropPct < poleMinDropPct) return Signal.HOLD;

        double flagHigh = PatternUtil.highestHigh(bars, flagStart, flagEnd);
        double bouncePct = (flagHigh - poleLow) / poleLow * 100.0;
        if (bouncePct > flagMaxBouncePct) return Signal.HOLD;

        double flagLow = PatternUtil.lowestLow(bars, flagStart, flagEnd);
        return bars.get(cur).close() < flagLow ? Signal.SELL : Signal.HOLD;
    }
}

