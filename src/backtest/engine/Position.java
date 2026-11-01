package backtest.engine;

import java.time.LocalDateTime;

/**
 * 롱/숏 포지션 통합.
 * quantity는 항상 양수, side로 롱/숏 구분.
 * MFE/MAE, 트레일링스탑, 진입 바 인덱스 지원.
 */
public class Position {

    private final PositionSide side;
    private final double quantity;
    private final double entryPrice;
    private final LocalDateTime entryTime;
    private final Order entryOrder;
    private final Double stopLossPrice;
    private final Double takeProfitPrice;
    private final int entryBarIndex;
    private final Double trailingStopPct;
    private double borrowFeeAccrued;
    private double highestPriceSinceEntry;
    private double lowestPriceSinceEntry;
    private Double trailingStopPrice;

    public Position(double quantity, double entryPrice, LocalDateTime entryTime, Order entryOrder) {
        this(PositionSide.LONG, quantity, entryPrice, entryTime, entryOrder, null, null, -1, null);
    }

    public Position(double quantity, double entryPrice, LocalDateTime entryTime, Order entryOrder,
                    Double stopLossPrice, Double takeProfitPrice) {
        this(PositionSide.LONG, quantity, entryPrice, entryTime, entryOrder, stopLossPrice, takeProfitPrice, -1, null);
    }

    public Position(PositionSide side, double quantity, double entryPrice, LocalDateTime entryTime,
                    Order entryOrder, Double stopLossPrice, Double takeProfitPrice) {
        this(side, quantity, entryPrice, entryTime, entryOrder, stopLossPrice, takeProfitPrice, -1, null);
    }

    public Position(PositionSide side, double quantity, double entryPrice, LocalDateTime entryTime,
                    Order entryOrder, Double stopLossPrice, Double takeProfitPrice,
                    int entryBarIndex, Double trailingStopPct) {
        if (quantity <= 0 || entryPrice <= 0) {
            throw new IllegalArgumentException("수량과 진입가는 0보다 커야 합니다.");
        }
        this.side = side;
        this.quantity = quantity;
        this.entryPrice = entryPrice;
        this.entryTime = entryTime;
        this.entryOrder = entryOrder;
        this.stopLossPrice = stopLossPrice;
        this.takeProfitPrice = takeProfitPrice;
        this.entryBarIndex = entryBarIndex;
        this.trailingStopPct = trailingStopPct;
        this.borrowFeeAccrued = 0;
        this.highestPriceSinceEntry = entryPrice;
        this.lowestPriceSinceEntry = entryPrice;
        this.trailingStopPrice = (trailingStopPct != null && trailingStopPct > 0)
                ? (isLong() ? entryPrice * (1 - trailingStopPct) : entryPrice * (1 + trailingStopPct))
                : null;
    }

    public PositionSide getSide() { return side; }
    public double getQuantity() { return quantity; }
    public double getEntryPrice() { return entryPrice; }
    public LocalDateTime getEntryTime() { return entryTime; }
    public Order getEntryOrder() { return entryOrder; }
    public Double getStopLossPrice() { return stopLossPrice; }
    public Double getTakeProfitPrice() { return takeProfitPrice; }
    public double getBorrowFeeAccrued() { return borrowFeeAccrued; }
    public void addBorrowFee(double fee) { borrowFeeAccrued += fee; }

    public boolean isLong() { return side == PositionSide.LONG; }
    public boolean isShort() { return side == PositionSide.SHORT; }

    public boolean hasStopLoss() { return stopLossPrice != null; }
    public boolean hasTakeProfit() { return takeProfitPrice != null; }
    public int getEntryBarIndex() { return entryBarIndex; }
    public Double getTrailingStopPct() { return trailingStopPct; }
    public Double getTrailingStopPrice() { return trailingStopPrice; }
    public boolean hasTrailingStop() { return trailingStopPct != null && trailingStopPct > 0; }

    /** 봉마다 호출: 고가/저가 반영 후 트레일링스탑 가격 갱신. 롱: highest*(1-ts%), 숏: lowest*(1+ts%) */
    public void updateBar(double barHigh, double barLow) {
        if (isLong()) {
            if (barHigh > highestPriceSinceEntry) highestPriceSinceEntry = barHigh;
            if (barLow < lowestPriceSinceEntry) lowestPriceSinceEntry = barLow;
            if (trailingStopPct != null && trailingStopPct > 0) {
                double newTs = highestPriceSinceEntry * (1 - trailingStopPct);
                if (trailingStopPrice == null || newTs > trailingStopPrice) trailingStopPrice = newTs;
            }
        } else {
            if (barLow < lowestPriceSinceEntry) lowestPriceSinceEntry = barLow;
            if (barHigh > highestPriceSinceEntry) highestPriceSinceEntry = barHigh;
            if (trailingStopPct != null && trailingStopPct > 0) {
                double newTs = lowestPriceSinceEntry * (1 + trailingStopPct);
                if (trailingStopPrice == null || newTs < trailingStopPrice) trailingStopPrice = newTs;
            }
        }
    }

    /** 트레일링스탑 터치: 롱=low<=trailingStopPrice, 숏=high>=trailingStopPrice */
    public boolean isTrailingStopHit(double barLow, double barHigh) {
        if (trailingStopPrice == null) return false;
        return isLong() ? barLow <= trailingStopPrice : barHigh >= trailingStopPrice;
    }

    /** MFE % (진입 대비 최대 유리한 가격). 롱: (highest-entry)/entry*100, 숏: (entry-lowest)/entry*100 */
    public double getMfePct() {
        return isLong()
                ? (highestPriceSinceEntry - entryPrice) / entryPrice * 100.0
                : (entryPrice - lowestPriceSinceEntry) / entryPrice * 100.0;
    }

    /** MAE % (진입 대비 최대 불리한 가격). 롱: (lowest-entry)/entry*100, 숏: (entry-highest)/entry*100 */
    public double getMaePct() {
        return isLong()
                ? (lowestPriceSinceEntry - entryPrice) / entryPrice * 100.0
                : (entryPrice - highestPriceSinceEntry) / entryPrice * 100.0;
    }

    /** 포지션 공시가치 (항상 양수) */
    public double getNotionalValue(double currentPrice) {
        return quantity * currentPrice;
    }

    /** 미실현 손익 (차입비용 제외): 롱=(현재-진입)*수량, 숏=(진입-현재)*수량 */
    public double getUnrealizedPnL(double currentPrice) {
        return isLong()
                ? (currentPrice - entryPrice) * quantity
                : (entryPrice - currentPrice) * quantity;
    }

    /** 미실현 손익 - 차입비용 반영 */
    public double getUnrealizedPnLNetOfBorrowFee(double currentPrice) {
        return getUnrealizedPnL(currentPrice) - borrowFeeAccrued;
    }

    /** 손절: 롱=low<=sl, 숏=high>=sl */
    public boolean isStopLossHit(double barLow, double barHigh) {
        if (stopLossPrice == null) return false;
        return isLong() ? barLow <= stopLossPrice : barHigh >= stopLossPrice;
    }

    /** 익절: 롱=high>=tp, 숏=low<=tp */
    public boolean isTakeProfitHit(double barLow, double barHigh) {
        if (takeProfitPrice == null) return false;
        return isLong() ? barHigh >= takeProfitPrice : barLow <= takeProfitPrice;
    }

    /** 기존 롱 전용 메서드 호환 */
    public boolean isStopLossHit(double barLow) {
        return isStopLossHit(barLow, Double.MAX_VALUE);
    }

    public boolean isTakeProfitHit(double barHigh) {
        return isTakeProfitHit(0, barHigh);
    }
}
