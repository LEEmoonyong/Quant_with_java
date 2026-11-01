package backtest.engine.execution;

import backtest.engine.Bar;

/**
 * 단순 거래량 한도: min(requestedQty, volume * volumeLimitPct)
 * 기존 volumeFillLimitPct 로직과 동일.
 */
public record SimpleVolumeFill() implements VolumeFillModel {

    @Override
    public double fillableQuantity(Bar bar, double requestedQty, double volumeLimitPct) {
        if (bar.volume() <= 0) return requestedQty;
        double pct = Math.max(0.01, Math.min(1.0, volumeLimitPct));
        double maxByVolume = Math.floor(bar.volume() * pct);
        if (maxByVolume < 1 && requestedQty >= 1) return 1;
        return Math.min(requestedQty, maxByVolume);
    }
}
