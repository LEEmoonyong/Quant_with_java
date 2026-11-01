package backtest.portfolio;

import java.time.LocalDateTime;

/**
 * 포트폴리오용 주문 (종목 포함).
 */
public record PortfolioOrder(
        String symbol,
        OrderType type,
        double quantity,
        double price,
        double executedPrice,
        double fee,
        LocalDateTime timestamp
) {
    public enum OrderType { BUY, SELL }

    public static PortfolioOrder buy(String symbol, double quantity, double price, double fee, LocalDateTime ts) {
        return new PortfolioOrder(symbol, OrderType.BUY, quantity, price, price, fee, ts);
    }

    public static PortfolioOrder sell(String symbol, double quantity, double price, double fee, LocalDateTime ts) {
        return new PortfolioOrder(symbol, OrderType.SELL, quantity, price, price, fee, ts);
    }

    public double getAmount() {
        return quantity * executedPrice;
    }
}
