package backtest.engine.risk;

import backtest.engine.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 리스크 평가용 컨텍스트.
 */
public record RiskContext(
        List<Bar> bars,
        int barIndex,
        Bar currentBar,
        Position position,
        List<Trade> trades,
        List<Double> equityCurve,
        double initialCapital,
        double currentEquity,
        double peakEquity,
        double dailyPnL,
        LocalDate currentDate,
        int consecutiveLosses,
        double symbolPnL,
        String symbol,
        double currentVolatility,
        MarketRegime regime,
        int positionCount,
        double baselineVolatility,
        ConcentrationProvider concentrationProvider
) {
    public double currentDrawdownPct() {
        return peakEquity > 0 ? ((peakEquity - currentEquity) / peakEquity) * 100 : 0;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private List<Bar> bars;
        private int barIndex;
        private Position position;
        private List<Trade> trades;
        private List<Double> equityCurve;
        private double initialCapital;
        private String symbol = "";
        private double currentVolatility;
        private MarketRegime regime = MarketRegime.UNKNOWN;
        private Integer positionCount;
        private double baselineVolatility;
        private ConcentrationProvider concentrationProvider;

        public Builder bars(List<Bar> bars) { this.bars = bars; return this; }
        public Builder barIndex(int i) { this.barIndex = i; return this; }
        public Builder position(Position p) { this.position = p; return this; }
        public Builder trades(List<Trade> t) { this.trades = t; return this; }
        public Builder equityCurve(List<Double> e) { this.equityCurve = e; return this; }
        public Builder initialCapital(double c) { this.initialCapital = c; return this; }
        public Builder symbol(String s) { this.symbol = s; return this; }
        public Builder currentVolatility(double v) { this.currentVolatility = v; return this; }
        public Builder regime(MarketRegime r) { this.regime = r; return this; }
        public Builder positionCount(int n) { this.positionCount = n; return this; }
        public Builder baselineVolatility(double v) { this.baselineVolatility = v; return this; }
        public Builder concentrationProvider(ConcentrationProvider p) { this.concentrationProvider = p; return this; }

        public RiskContext build() {
            Bar bar = bars != null && barIndex >= 0 && barIndex < bars.size() ? bars.get(barIndex) : null;
            double equity = equityCurve != null && !equityCurve.isEmpty() ? equityCurve.get(equityCurve.size() - 1) : initialCapital;
            double peak = computePeak(equityCurve, initialCapital);
            double dailyPnL = computeDailyPnL(trades, bar != null ? bar.timestamp().toLocalDate() : null);
            int consec = computeConsecutiveLosses(trades);
            double symPnL = symbolPnL(trades);
            int posCount = positionCount != null ? positionCount : (position != null ? 1 : 0);

            return new RiskContext(
                    bars, barIndex, bar, position, trades != null ? trades : List.of(),
                    equityCurve != null ? equityCurve : List.of(), initialCapital, equity, peak,
                    dailyPnL, bar != null ? bar.timestamp().toLocalDate() : null,
                    consec, symPnL, symbol, currentVolatility, regime,
                    posCount, baselineVolatility, concentrationProvider);
        }

        private double computePeak(List<Double> curve, double init) {
            if (curve == null || curve.isEmpty()) return init;
            double peak = init;
            for (double e : curve) { if (e > peak) peak = e; }
            return peak;
        }

        private double computeDailyPnL(List<Trade> trades, LocalDate date) {
            if (trades == null || date == null) return 0;
            return trades.stream()
                    .filter(t -> t.exitTime().toLocalDate().equals(date))
                    .mapToDouble(Trade::pnl)
                    .sum();
        }

        private int computeConsecutiveLosses(List<Trade> trades) {
            if (trades == null || trades.isEmpty()) return 0;
            int n = 0;
            for (int i = trades.size() - 1; i >= 0; i--) {
                if (!trades.get(i).isWinner()) n++;
                else break;
            }
            return n;
        }

        private double symbolPnL(List<Trade> trades) {
            if (trades == null) return 0;
            return trades.stream().mapToDouble(Trade::pnl).sum();
        }
    }
}
