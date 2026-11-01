package backtest.rule.pattern;

import backtest.engine.Bar;
import backtest.engine.Signal;
import backtest.engine.StrategyContext;
import backtest.engine.rule.EntryRule;

import java.util.List;

/**
 * 컵앤핸들(Cup and Handle) 진입 규칙.
 * <p>
 * 정의(휴리스틱):
 * - 컵 구간: 좌/우 림(high)이 유사하고, 그 사이 저점(low)이 충분히 깊게 형성됨
 * - 핸들 구간: 우측 림 근처에서 얕은 되돌림 후 횡보
 * - 현재 종가가 우측 림을 돌파하면 BUY
 */
public class CupAndHandleEntryRule implements EntryRule {
    private final int cupMinBars;
    private final int cupMaxBars;
    private final double cupDepthMinPct;
    private final double cupDepthMaxPct;
    private final int handleMaxBars;
    private final double handleMaxDepthPct;

    public CupAndHandleEntryRule(int cupMinBars, int cupMaxBars,
                                 double cupDepthMinPct, double cupDepthMaxPct,
                                 int handleMaxBars, double handleMaxDepthPct) {
        this.cupMinBars = cupMinBars;
        this.cupMaxBars = cupMaxBars;
        this.cupDepthMinPct = cupDepthMinPct;
        this.cupDepthMaxPct = cupDepthMaxPct;
        this.handleMaxBars = handleMaxBars;
        this.handleMaxDepthPct = handleMaxDepthPct;
    }

    @Override
    public Signal evaluate(StrategyContext ctx) {
        List<Bar> bars = ctx.visibleBars();
        int cur = ctx.currentIndex();
        if (cur < cupMinBars + handleMaxBars + 2) return Signal.HOLD;

        for (int cupBars = cupMinBars; cupBars <= cupMaxBars; cupBars += 5) {
            int handleEnd = cur - 1;
            int handleStart = handleEnd - handleMaxBars;
            int cupEnd = handleStart;
            int cupStart = cupEnd - cupBars;
            if (cupStart < 0 || handleStart < 0) continue;

            double cupLeftRim = bars.get(cupStart).high();
            double cupRightRim = bars.get(cupEnd).high();
            double cupBottom = PatternUtil.lowestLow(bars, cupStart, cupEnd);

            if (cupLeftRim <= 0) continue;
            if (Math.abs(cupLeftRim - cupRightRim) / cupLeftRim > 0.03) continue;

            double cupDepthPct = (cupLeftRim - cupBottom) / cupLeftRim * 100.0;
            if (cupDepthPct < cupDepthMinPct || cupDepthPct > cupDepthMaxPct) continue;

            double handleLow = PatternUtil.lowestLow(bars, handleStart, handleEnd);
            if (cupRightRim <= 0) continue;
            double handleDepthPct = (cupRightRim - handleLow) / cupRightRim * 100.0;
            if (handleDepthPct > handleMaxDepthPct) continue;

            if (bars.get(cur).close() > cupRightRim) {
                return Signal.BUY;
            }
        }
        return Signal.HOLD;
    }
}

