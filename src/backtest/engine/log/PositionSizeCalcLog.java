package backtest.engine.log;

import java.time.LocalDateTime;

/**
 * 포지션 크기 계산 근거.
 */
public record PositionSizeCalcLog(
        int barIndex,
        LocalDateTime timestamp,
        double availableCash,
        double volumeLimitPct,
        double requestedPositionSizePct,
        double fillPrice,
        long qtyByCash,
        long qtyByVolume,
        long finalQty,
        String constraintApplied
) {
    public static PositionSizeCalcLog of(int barIndex, LocalDateTime ts,
                                         double availableCash, double volumeLimitPct, double requestedPct,
                                         double fillPrice, long qtyByCash, long qtyByVolume, long finalQty) {
        String constraint = qtyByCash <= qtyByVolume ? "CASH" : "VOLUME";
        return new PositionSizeCalcLog(barIndex, ts, availableCash, volumeLimitPct, requestedPct,
                fillPrice, qtyByCash, qtyByVolume, finalQty, constraint);
    }
}
