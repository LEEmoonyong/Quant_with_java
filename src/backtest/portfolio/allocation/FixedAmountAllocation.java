package backtest.portfolio.allocation;

import backtest.portfolio.Portfolio;

/**
 * 고정 금액 배분.
 */
public record FixedAmountAllocation(double amountPerPosition) implements AllocationPolicy {

    @Override
    public double allocate(String symbol, double price, Portfolio portfolio, AllocationContext ctx) {
        return Math.min(amountPerPosition, ctx.availableCash());
    }
}
