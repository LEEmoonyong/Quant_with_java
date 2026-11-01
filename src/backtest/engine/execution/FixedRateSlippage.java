package backtest.engine.execution;

import backtest.engine.Bar;

/**
 * 고정 비율 슬리피지.
 */
public record FixedRateSlippage(double rate) implements SlippageModel {

    @Override
    public double apply(Bar bar, boolean isBuy, double quantity, double basePrice) {
        return isBuy ? basePrice * (1 + rate) : basePrice * (1 - rate);
    }
}
