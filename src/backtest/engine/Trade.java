package backtest.engine;

import java.time.LocalDateTime;

/**
 * 완료된 round-trip 거래 (진입 → 청산).
 * 롱/숏 모두 지원.
 */
public record Trade(
        Order entryOrder,
        Order exitOrder,
        PositionSide side,
        double quantity,
        double pnl,
        double returnPct,
        double borrowFee,
        LocalDateTime entryTime,
        LocalDateTime exitTime,
        boolean isForceClose
) {
    public Trade(Order entryOrder, Order exitOrder, double quantity, double pnl,
                 double returnPct, LocalDateTime entryTime, LocalDateTime exitTime) {
        this(entryOrder, exitOrder, PositionSide.LONG, quantity, pnl, returnPct, 0, entryTime, exitTime, false);
    }

    public Trade {
        if (quantity <= 0) {
            throw new IllegalArgumentException("수량은 0보다 커야 합니다.");
        }
    }

    public boolean isWinner() { return pnl > 0; }
    public boolean isLong() { return side == PositionSide.LONG; }
    public boolean isShort() { return side == PositionSide.SHORT; }
}
