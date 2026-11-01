package backtest.rule.pattern;

import backtest.engine.Bar;
import backtest.engine.Signal;
import backtest.engine.StrategyContext;
import backtest.engine.rule.EntryRule;

import java.util.ArrayList;
import java.util.List;

/**
 * 역 헤드앤숄더(Inverse Head and Shoulders) 진입 규칙.
 * <p>
 * 정의(휴리스틱):
 * - lookbackBars 구간에서 pivot low 3개(좌어깨/머리/우어깨)를 찾음
 * - 머리 저점이 어깨들보다 headDepthMinPct 이상 더 낮음
 * - 좌/우 어깨의 저점이 shoulderTolerancePct 이내로 유사
 * - 넥라인(좌어깨~우어깨 사이 최고가)을 현재 종가가 neckLineBreakConfirm% 이상 돌파하면 BUY
 */
public class InverseHeadAndShouldersEntryRule implements EntryRule {
    private final int lookbackBars;
    private final double shoulderTolerancePct;
    private final double headDepthMinPct;
    private final double neckLineBreakConfirm;

    public InverseHeadAndShouldersEntryRule(int lookbackBars, double shoulderTolerancePct, double headDepthMinPct, double neckLineBreakConfirm) {
        this.lookbackBars = lookbackBars;
        this.shoulderTolerancePct = shoulderTolerancePct;
        this.headDepthMinPct = headDepthMinPct;
        this.neckLineBreakConfirm = neckLineBreakConfirm;
    }

    @Override
    public Signal evaluate(StrategyContext ctx) {
        List<Bar> bars = ctx.visibleBars();
        int cur = ctx.currentIndex();
        if (bars.size() < lookbackBars || cur < lookbackBars) return Signal.HOLD;

        int from = Math.max(0, cur - lookbackBars);
        int to = cur - 1;

        List<Integer> pivL = new ArrayList<>();
        int w = 2;
        for (int i = from + w; i <= to - w; i++) {
            if (PatternUtil.isPivotLow(bars, i, w)) pivL.add(i);
        }
        if (pivL.size() < 3) return Signal.HOLD;

        int rs = pivL.get(pivL.size() - 1);
        int head = pivL.get(pivL.size() - 2);
        int ls = pivL.get(pivL.size() - 3);
        if (!(ls < head && head < rs)) return Signal.HOLD;

        double lsLow = bars.get(ls).low();
        double headLow = bars.get(head).low();
        double rsLow = bars.get(rs).low();
        if (lsLow <= 0 || rsLow <= 0) return Signal.HOLD;

        double shoulderDiffPct = Math.abs(lsLow - rsLow) / lsLow * 100.0;
        if (shoulderDiffPct > shoulderTolerancePct) return Signal.HOLD;

        // head가 어깨보다 충분히 깊어야
        double shoulderAvg = (lsLow + rsLow) / 2.0;
        if (shoulderAvg <= 0) return Signal.HOLD;
        double headDepthPct = (shoulderAvg - headLow) / shoulderAvg * 100.0;
        if (headDepthPct < headDepthMinPct) return Signal.HOLD;

        double neckline = PatternUtil.highestHigh(bars, ls, rs);
        double confirm = neckline * (1.0 + neckLineBreakConfirm / 100.0);
        return bars.get(cur).close() >= confirm ? Signal.BUY : Signal.HOLD;
    }
}

