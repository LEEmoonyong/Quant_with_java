package backtest.rule;

import backtest.engine.Bar;
import backtest.engine.Signal;
import backtest.engine.StrategyContext;
import backtest.engine.rule.EntryRule;

import java.util.List;

/**
 * 거래량 스파이크 진입: 현재 거래량이 N일 평균 대비 minRatio 이상일 때 BUY.
 */
public class VolumeSpikeEntryRule implements EntryRule {

    private final int lookbackPeriod;
    private final double minRatio;

    public VolumeSpikeEntryRule(int lookbackPeriod, double minRatio) {
        this.lookbackPeriod = Math.max(1, lookbackPeriod);
        this.minRatio = Math.max(0.5, minRatio);
    }

    @Override
    public Signal evaluate(StrategyContext ctx) {
        List<Bar> bars = ctx.bars();
        int i = ctx.currentIndex();
        if (i < lookbackPeriod || bars.get(i).volume() <= 0) return Signal.HOLD;

        double sum = 0;
        for (int j = i - lookbackPeriod; j < i; j++) {
            sum += bars.get(j).volume();
        }
        double avgVol = sum / lookbackPeriod;
        if (avgVol <= 0) return Signal.HOLD;

        return bars.get(i).volume() >= avgVol * minRatio ? Signal.BUY : Signal.HOLD;
    }
}
