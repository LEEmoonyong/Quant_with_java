package backtest.portfolio;

import java.time.LocalDateTime;

/**
 * 종목별 포지션.
 */
public class PortfolioPosition {

    private final String symbol;
    private final String sector;
    private double quantity;
    private double entryPrice;
    private final LocalDateTime entryTime;
    private final PortfolioOrder entryOrder;
    private Double stopLossPrice;
    private Double takeProfitPrice;

    public PortfolioPosition(String symbol, String sector, double quantity, double entryPrice,
                             LocalDateTime entryTime, PortfolioOrder entryOrder,
                             Double stopLossPrice, Double takeProfitPrice) {
        this.symbol = symbol;
        this.sector = sector != null ? sector : "";
        this.quantity = quantity;
        this.entryPrice = entryPrice;
        this.entryTime = entryTime;
        this.entryOrder = entryOrder;
        this.stopLossPrice = stopLossPrice;
        this.takeProfitPrice = takeProfitPrice;
    }

    public String getSymbol() { return symbol; }
    public String getSector() { return sector; }
    public double getQuantity() { return quantity; }
    public double getEntryPrice() { return entryPrice; }
    public double getMarketValue(double currentPrice) { return quantity * currentPrice; }

    public void addQuantity(double qty, double price) {
        double totalQty = quantity + qty;
        double totalCost = quantity * entryPrice + qty * price;
        quantity = totalQty;
        entryPrice = totalQty > 0 ? totalCost / totalQty : price;
    }

    public void reduceQuantity(double qty) {
        quantity = Math.max(0, quantity - qty);
    }

    public LocalDateTime getEntryTime() { return entryTime; }
    public PortfolioOrder getEntryOrder() { return entryOrder; }
}
