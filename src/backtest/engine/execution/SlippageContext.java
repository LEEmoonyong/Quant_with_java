package backtest.engine.execution;

import backtest.engine.Bar;

/**
 * 슬리피지 계산 시 추가 컨텍스트.
 * 유동성, 종목별 차등 슬리피지 적용에 사용.
 */
public record SlippageContext(
        String symbol,
        Bar bar,
        double quantity,
        double basePrice,
        double avgVolume20
) {
    public static SlippageContext of(String symbol, Bar bar, double quantity, double basePrice) {
        return new SlippageContext(symbol, bar, quantity, basePrice, 0);
    }

    public static SlippageContext of(String symbol, Bar bar, double quantity, double basePrice, double avgVolume20) {
        return new SlippageContext(symbol, bar, quantity, basePrice, avgVolume20);
    }
}
