package backtest.rule.pattern;

import backtest.engine.Bar;
import backtest.engine.Signal;
import backtest.engine.StrategyContext;
import backtest.engine.rule.ExitRule;

import java.util.List;

/**
 * 다이아몬드 탑(Diamond Top) 청산 규칙.
 * <p>
 * 정의(휴리스틱):
 * - lookbackBars 구간을 확장(expansionBars) + 수축(contractionBars) 두 단계로 분리
 * - 확장 단계에서 변동폭이 증가하고, 수축 단계에서 변동폭이 감소
 * - 현재 종가가 수축 구간의 최저가를 breakdownConfirmPct 이상 하향 이탈하면 SELL
 */
public class DiamondTopExitRule implements ExitRule {
    private final int lookbackBars;
    private final int expansionBars;
    private final int contractionBars;
    private final double breakdownConfirmPct;

    public DiamondTopExitRule(int lookbackBars, int expansionBars, int contractionBars, double breakdownConfirmPct) {
        this.lookbackBars = lookbackBars;
        this.expansionBars = expansionBars;
        this.contractionBars = contractionBars;
        this.breakdownConfirmPct = breakdownConfirmPct;
    }

    @Override
    public Signal evaluate(StrategyContext ctx) {
        List<Bar> bars = ctx.visibleBars();
        int cur = ctx.currentIndex();
        int need = lookbackBars + 3;
        if (cur < need) return Signal.HOLD;

        int from = Math.max(0, cur - lookbackBars);
        int to = cur - 1;
        int split = Math.max(from + 3, Math.min(to - 3, from + expansionBars));
        int contractionStart = Math.max(split, to - contractionBars);

        double hiExp = PatternUtil.highestHigh(bars, from, split);
        double loExp = PatternUtil.lowestLow(bars, from, split);
        double hiCon = PatternUtil.highestHigh(bars, contractionStart, to);
        double loCon = PatternUtil.lowestLow(bars, contractionStart, to);
        double wExp = hiExp - loExp;
        double wCon = hiCon - loCon;
        if (wExp <= 0) return Signal.HOLD;

        // 확장 → 수축 조건
        if (!(wCon < wExp)) return Signal.HOLD;

        double support = loCon;
        double confirm = support * (1.0 - breakdownConfirmPct / 100.0);
        return bars.get(cur).close() <= confirm ? Signal.SELL : Signal.HOLD;
    }
}

