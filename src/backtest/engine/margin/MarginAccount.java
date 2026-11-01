package backtest.engine.margin;

import backtest.engine.Position;

import java.util.List;

/**
 * 증거금·레버리지·마진 콜·청산 관리.
 */
public class MarginAccount {

    private double cash;
    private double peakEquity;
    private final double leverage;
    private final double maintenanceMarginRate;
    private final double liquidationMarginLevel;

    public MarginAccount(double initialCash, double leverage,
                         double maintenanceMarginRate, double liquidationMarginLevel) {
        this.cash = initialCash;
        this.peakEquity = initialCash;
        this.leverage = leverage;
        this.maintenanceMarginRate = maintenanceMarginRate;
        this.liquidationMarginLevel = liquidationMarginLevel;
    }

    public double getCash() { return cash; }
    public void addCash(double amount) { cash += amount; }
    public void deductCash(double amount) { cash -= amount; }

    /** 사용증거금 = Σ(포지션 공시가치 / 레버리지) */
    public double getUsedMargin(List<Position> positions, double currentPrice) {
        if (positions == null || positions.isEmpty()) return 0;
        return positions.stream()
                .mapToDouble(p -> p.getNotionalValue(currentPrice) / leverage)
                .sum();
    }

    /** 유지증거금 = 사용증거금 × 유지증거금률 */
    public double getMaintenanceMargin(List<Position> positions, double currentPrice) {
        return getUsedMargin(positions, currentPrice) * maintenanceMarginRate;
    }

    /**
     * 자산 = 현금 + Σ(포지션 시장가치).
     * 롱: marketValue = quantity * currentPrice
     * 숏: marketValue = -quantity * currentPrice - borrowFee (청산 비용 및 차입비)
     * (기존 cash+unrealizedPnL은 롱 시 cost basis 누락으로 equity 과소계산 → 청산 시 급등 발생)
     */
    public double getEquity(List<Position> positions, double currentPrice) {
        double equity = cash;
        if (positions != null) {
            for (Position p : positions) {
                if (p.isLong()) {
                    equity += p.getQuantity() * currentPrice;
                } else {
                    equity -= p.getQuantity() * currentPrice;
                    equity -= p.getBorrowFeeAccrued();
                }
            }
        }
        return equity;
    }

    /** 마진 레벨 = Equity / UsedMargin */
    public double getMarginLevel(List<Position> positions, double currentPrice) {
        double used = getUsedMargin(positions, currentPrice);
        if (used <= 0) return Double.POSITIVE_INFINITY;
        return getEquity(positions, currentPrice) / used;
    }

    /** 마진 콜: Equity < 유지증거금 */
    public boolean isMarginCall(List<Position> positions, double currentPrice) {
        double equity = getEquity(positions, currentPrice);
        double maintenance = getMaintenanceMargin(positions, currentPrice);
        return equity < maintenance;
    }

    /** 청산: 마진 레벨 <= 청산 기준 */
    public boolean isLiquidated(List<Position> positions, double currentPrice) {
        double level = getMarginLevel(positions, currentPrice);
        return level <= liquidationMarginLevel;
    }

    public void updatePeakEquity(double equity) {
        if (equity > peakEquity) peakEquity = equity;
    }
}
