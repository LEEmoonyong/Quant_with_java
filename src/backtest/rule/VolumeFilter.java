package backtest.rule;

import backtest.engine.*;
import backtest.engine.rule.Filter;

import java.util.List;

/**
 * 거래량 필터: 현재 거래량이 N일 평균 대비 minRatio 이상일 때만 진입 허용.
 */
public class VolumeFilter implements Filter {

    private final int lookbackPeriod;
    private final double minRatio;

    public VolumeFilter(int lookbackPeriod, double minRatio) {
        if (lookbackPeriod < 1) {
            throw new IllegalArgumentException("lookbackPeriod는 1 이상이어야 합니다.");
        }
        this.lookbackPeriod = lookbackPeriod;
        this.minRatio = Math.max(0, minRatio);
    }

    public VolumeFilter(int lookbackPeriod) {
        this(lookbackPeriod, 1.0);
    }

    @Override
    public boolean allow(StrategyContext ctx) {
        List<Bar> bars = ctx.bars();
        int i = ctx.currentIndex();
        if (i < lookbackPeriod || bars.get(i).volume() <= 0) return false;

        double sum = 0;
        for (int j = i - lookbackPeriod; j < i; j++) {
            sum += bars.get(j).volume();
        }
        double avgVol = sum / lookbackPeriod;
        if (avgVol <= 0) return true;

        return bars.get(i).volume() >= avgVol * minRatio;
    }
}
