package backtest.engine.execution;

import backtest.engine.Bar;

/**
 * 거래량 기반 슬리피지.
 * 주문량/봉거래량 비율에 따라 슬리피지 증가.
 */
public record VolumeBasedSlippage(double baseRate, double volumeImpactFactor) implements SlippageModel {

    public VolumeBasedSlippage(double baseRate) {
        this(baseRate, 0.1);
    }

    @Override
    public double apply(Bar bar, boolean isBuy, double quantity, double basePrice) {
        if (bar.volume() <= 0) return basePrice;
        double volumeRatio = quantity / bar.volume();
        double slippage = baseRate + volumeImpactFactor * Math.min(volumeRatio, 1.0);
        return isBuy ? basePrice * (1 + slippage) : basePrice * (1 - slippage);
    }
}
