package backtest.portfolio;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * 포트폴리오: 현금, 포지션, 총자산 관리.
 */
public class Portfolio {

    private double cash;
    private final Map<String, PortfolioPosition> positions = new HashMap<>();
    private double peakEquity;

    public Portfolio(double initialCash) {
        this.cash = initialCash;
        this.peakEquity = initialCash;
    }

    public double getCash() { return cash; }
    public void addCash(double amount) { cash += amount; }
    public void deductCash(double amount) { cash -= amount; }

    public Map<String, PortfolioPosition> getPositions() {
        return Collections.unmodifiableMap(positions);
    }

    public PortfolioPosition getPosition(String symbol) {
        return positions.get(symbol);
    }

    public void addPosition(PortfolioPosition pos) {
        positions.put(pos.getSymbol(), pos);
    }

    public void removePosition(String symbol) {
        positions.remove(symbol);
    }

    public double getTotalEquity(Map<String, Double> currentPrices) {
        double equity = cash;
        for (PortfolioPosition p : positions.values()) {
            Double price = currentPrices.get(p.getSymbol());
            if (price != null && price > 0) equity += p.getMarketValue(price);
        }
        return equity;
    }

    public double getAvailableCash() { return cash; }

    public double getWeight(String symbol, double price, double totalEquity) {
        PortfolioPosition p = positions.get(symbol);
        if (p == null || totalEquity <= 0) return 0;
        return p.getMarketValue(price) / totalEquity * 100.0;
    }

    public double getSectorWeight(String sector, Map<String, Double> prices, double totalEquity) {
        if (totalEquity <= 0) return 0;
        return positions.values().stream()
                .filter(p -> sector.equals(p.getSector()))
                .mapToDouble(p -> p.getMarketValue(prices.getOrDefault(p.getSymbol(), 0.0)))
                .sum() / totalEquity * 100.0;
    }

    public int getPositionCount() { return positions.size(); }

    public void updatePeakEquity(double equity) {
        if (equity > peakEquity) peakEquity = equity;
    }

    public double getPeakEquity() { return peakEquity; }
}
