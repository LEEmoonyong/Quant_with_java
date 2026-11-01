package backtest.portfolio.allocation;

import backtest.portfolio.Portfolio;

/**
 * ATR 기반 리스크 배분.
 */
public record AtrRiskAllocation(double riskPct) implements AllocationPolicy {

    @Override
    public double allocate(String symbol, double price, Portfolio portfolio, AllocationContext ctx) {
        if (ctx.atr() <= 0 || price <= 0) return 0;
        double riskAmount = ctx.totalEquity() * riskPct;
        double positionSize = riskAmount / ctx.atr();
        return Math.min(positionSize * price, ctx.availableCash());
    }
}
