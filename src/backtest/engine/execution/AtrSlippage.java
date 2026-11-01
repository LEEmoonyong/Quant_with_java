package backtest.engine.execution;

import backtest.engine.Bar;
import backtest.engine.Indicators;

import java.util.List;

/**
 * ATR(변동성) 기반 슬리피지.
 */
public record AtrSlippage(double atrMultiplier) implements SlippageModel {

    public AtrSlippage() {
        this(0.5);
    }

    @Override
    public double apply(Bar bar, boolean isBuy, double quantity, double basePrice) {
        return basePrice; // 단일 Bar에서는 ATR 계산 불가, 호출부에서 bars 전달 필요
    }

    /**
     * bars와 currentIndex로 ATR 계산 후 슬리피지 적용.
     */
    public double apply(List<Bar> bars, int currentIndex, boolean isBuy, double basePrice, int atrPeriod) {
        if (bars == null || currentIndex < atrPeriod) return basePrice;
        double atr = Indicators.atr(bars, Math.max(0, currentIndex - atrPeriod), currentIndex + 1, atrPeriod);
        if (atr <= 0) return basePrice;
        double slippage = atr * atrMultiplier / basePrice;
        return isBuy ? basePrice * (1 + slippage) : basePrice * (1 - slippage);
    }
}
