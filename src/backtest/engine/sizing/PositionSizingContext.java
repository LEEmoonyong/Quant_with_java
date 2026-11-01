package backtest.engine.sizing;

import backtest.engine.Bar;
import backtest.engine.indicator.IndicatorService;

import java.util.List;

/**
 * 포지션 사이징 계산에 필요한 컨텍스트.
 */
public record PositionSizingContext(
        List<Bar> bars,
        int barIndex,
        double fillPrice,
        double cash,
        double equity,
        Double stopLossPct,
        Double takeProfitPct,
        boolean isShort,
        double initialCapital,
        double maxLossPctPerAccount,
        IndicatorService indicatorService
) {
    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private List<Bar> bars = List.of();
        private int barIndex = 0;
        private double fillPrice;
        private double cash;
        private double equity;
        private Double stopLossPct;
        private Double takeProfitPct;
        private boolean isShort;
        private double initialCapital;
        private double maxLossPctPerAccount = 0.02;
        private IndicatorService indicatorService;

        public Builder bars(List<Bar> v) { bars = v; return this; }
        public Builder barIndex(int v) { barIndex = v; return this; }
        public Builder fillPrice(double v) { fillPrice = v; return this; }
        public Builder cash(double v) { cash = v; return this; }
        public Builder equity(double v) { equity = v; return this; }
        public Builder stopLossPct(Double v) { stopLossPct = v; return this; }
        public Builder takeProfitPct(Double v) { takeProfitPct = v; return this; }
        public Builder isShort(boolean v) { isShort = v; return this; }
        public Builder initialCapital(double v) { initialCapital = v; return this; }
        public Builder maxLossPctPerAccount(double v) { maxLossPctPerAccount = v; return this; }
        public Builder indicatorService(IndicatorService v) { indicatorService = v; return this; }

        public PositionSizingContext build() {
            return new PositionSizingContext(
                    bars != null ? bars : List.of(), barIndex, fillPrice, cash, equity,
                    stopLossPct, takeProfitPct, isShort, initialCapital,
                    maxLossPctPerAccount, indicatorService);
        }
    }
}
