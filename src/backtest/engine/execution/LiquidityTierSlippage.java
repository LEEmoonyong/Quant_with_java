package backtest.engine.execution;

import backtest.engine.Bar;

import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * 거래량(유동성) 구간별 슬리피지 차등 적용.
 * 거래량이 적을수록 슬리피지 비율 증가.
 */
public class LiquidityTierSlippage implements SlippageModel {

    /** 거래량(volume) 하한 → 슬리피지 비율. 키는 오름차순. */
    private final NavigableMap<Double, Double> volumeToRate;

    public LiquidityTierSlippage(NavigableMap<Double, Double> volumeToRate) {
        this.volumeToRate = volumeToRate != null && !volumeToRate.isEmpty()
                ? new TreeMap<>(volumeToRate)
                : defaultTierMap();
    }

    /**
     * 기본 구간: volume < 10만 → 0.005, 10만~100만 → 0.002, 100만~ → 0.001
     */
    public static LiquidityTierSlippage defaultTiers() {
        return new LiquidityTierSlippage(defaultTierMap());
    }

    private static NavigableMap<Double, Double> defaultTierMap() {
        var m = new TreeMap<Double, Double>();
        m.put(0.0, 0.005);
        m.put(100_000.0, 0.002);
        m.put(1_000_000.0, 0.001);
        return m;
    }

    @Override
    public double apply(Bar bar, boolean isBuy, double quantity, double basePrice) {
        double vol = bar.volume() > 0 ? bar.volume() : 0;
        Double rate = volumeToRate.floorEntry(vol) != null
                ? volumeToRate.floorEntry(vol).getValue()
                : volumeToRate.lastEntry().getValue();
        return isBuy ? basePrice * (1 + rate) : basePrice * (1 - rate);
    }
}
