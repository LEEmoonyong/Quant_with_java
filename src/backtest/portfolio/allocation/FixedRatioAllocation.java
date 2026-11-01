package backtest.portfolio.allocation;

import backtest.portfolio.Portfolio;

/**
 * 고정 비율 배분 (총자산의 N%).
 */
public record FixedRatioAllocation(double pctPerPosition) implements AllocationPolicy {

    @Override
    public double allocate(String symbol, double price, Portfolio portfolio, AllocationContext ctx) {
        double target = ctx.totalEquity() * pctPerPosition;
        return Math.min(target, ctx.availableCash());
    }
}
