package backtest.portfolio;

import backtest.engine.Bar;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 동일 비중 리밸런싱 전략.
 */
public class EqualWeightRebalanceStrategy implements PortfolioStrategy {

    private final double cashReservePct; // 현금 유지 비율 (0.02 = 2%)

    public EqualWeightRebalanceStrategy() {
        this(0.02);
    }

    public EqualWeightRebalanceStrategy(double cashReservePct) {
        this.cashReservePct = Math.max(0, Math.min(1, cashReservePct));
    }

    @Override
    public List<PortfolioOrder> generateRebalanceOrders(
            Portfolio portfolio,
            Map<String, Double> prices,
            LocalDate date,
            PortfolioConfig config,
            MultiAssetTimeSeries data
    ) {
        List<String> universe = config.targetUniverse();
        if (universe == null || universe.isEmpty()) universe = new ArrayList<>(data.getSymbols());
        int symbolsWithPrice = 0;
        for (String s : universe) {
            if (prices.getOrDefault(s, 0.0) > 0) symbolsWithPrice++;
        }
        if (symbolsWithPrice == 0) return List.of();

        double equity = portfolio.getTotalEquity(prices);
        double investablePct = 1.0 - cashReservePct;
        double targetPerSymbol = equity * investablePct / symbolsWithPrice;
        double maxPerSymbol = config.maxSymbolWeightPct() / 100.0 * equity;
        targetPerSymbol = Math.min(targetPerSymbol, maxPerSymbol);

        LocalDateTime ts = date.atTime(9, 0);
        double feeRate = config.feeRate();
        List<PortfolioOrder> orders = new ArrayList<>();

        for (String symbol : universe) {
            Double price = prices.get(symbol);
            if (price == null || price <= 0) continue;

            PortfolioPosition pos = portfolio.getPosition(symbol);
            double currentValue = pos != null ? pos.getMarketValue(price) : 0;
            double targetValue = targetPerSymbol;
            double diff = targetValue - currentValue;

            double minOrderValue = price * 1.1; // 최소 1주 이상
            if (Math.abs(diff) < minOrderValue) continue;

            double qty = Math.abs(diff) / price;
            double fee = qty * price * feeRate;

            if (diff > 0) {
                if (portfolio.getAvailableCash() >= diff + fee) {
                    orders.add(PortfolioOrder.buy(symbol, qty, price, fee, ts));
                }
            } else {
                if (pos != null && pos.getQuantity() >= qty) {
                    orders.add(PortfolioOrder.sell(symbol, qty, price, fee, ts));
                }
            }
        }
        return orders;
    }
}
