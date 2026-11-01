package backtest.portfolio;

import java.util.Collections;
import java.util.List;

/**
 * 포트폴리오 백테스트 결과.
 */
public record PortfolioResult(
        List<PortfolioTrade> trades,
        List<Double> equityCurve,
        PortfolioMetrics metrics,
        PortfolioConfig config
) {
    public PortfolioResult {
        trades = trades != null ? List.copyOf(trades) : Collections.emptyList();
        equityCurve = equityCurve != null ? List.copyOf(equityCurve) : Collections.emptyList();
    }

    public record PortfolioMetrics(
            double totalReturnPct,
            double maxDrawdownPct,
            double sharpeRatio,
            int totalTrades,
            double winRatePct,
            double totalFees
    ) {
        public static PortfolioMetrics from(List<PortfolioTrade> trades, List<Double> equityCurve, double initialCapital) {
            if (equityCurve == null || equityCurve.isEmpty()) {
                return new PortfolioMetrics(0, 0, 0, 0, 0, 0);
            }
            double finalCap = equityCurve.get(equityCurve.size() - 1);
            double totalReturnPct = initialCapital > 0 ? ((finalCap - initialCapital) / initialCapital) * 100 : 0;
            double maxDrawdownPct = maxDrawdown(equityCurve);
            double sharpeRatio = sharpe(equityCurve);
            int totalTrades = trades != null ? trades.size() : 0;
            long wins = trades != null ? trades.stream().filter(PortfolioTrade::isWinner).count() : 0;
            double winRatePct = totalTrades > 0 ? (wins * 100.0 / totalTrades) : 0;
            double totalFees = trades != null ? trades.stream()
                    .mapToDouble(t -> t.entryOrder().fee() + t.exitOrder().fee()).sum() : 0;
            return new PortfolioMetrics(totalReturnPct, maxDrawdownPct, sharpeRatio, totalTrades, winRatePct, totalFees);
        }

        private static double maxDrawdown(List<Double> eq) {
            double peak = eq.get(0);
            double maxDd = 0;
            for (double e : eq) {
                if (e > peak) peak = e;
                if (peak > 0) {
                    double dd = (peak - e) / peak * 100;
                    if (dd > maxDd) maxDd = dd;
                }
            }
            return maxDd;
        }

        private static double sharpe(List<Double> eq) {
            if (eq.size() < 2) return 0;
            double sum = 0;
            int n = 0;
            for (int i = 1; i < eq.size(); i++) {
                double prev = eq.get(i - 1);
                if (prev > 0) {
                    sum += (eq.get(i) - prev) / prev;
                    n++;
                }
            }
            if (n == 0) return 0;
            double mean = sum / n;
            double var = 0;
            for (int i = 1; i < eq.size(); i++) {
                double prev = eq.get(i - 1);
                if (prev > 0) {
                    double r = (eq.get(i) - prev) / prev;
                    var += (r - mean) * (r - mean);
                }
            }
            double std = n > 0 ? Math.sqrt(var / n) : 0;
            return std > 0 ? (mean / std) * Math.sqrt(252) : 0;
        }
    }
}
