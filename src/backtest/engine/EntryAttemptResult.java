package backtest.engine;

import java.time.LocalDateTime;

/**
 * 진입 시도 결과. 성공 시 position만 있고, 실패 시 거부 사유와 진단 정보.
 */
public record EntryAttemptResult(
        Position position,
        String rejectedReason,
        String explanation,
        LocalDateTime timestamp,
        double rawFillPrice,
        double availableCash,
        String positionSizingMode,
        Double positionSizeValue,
        double calculatedQuantity,
        double estimatedGrossCost,
        double estimatedCommission,
        double estimatedTotalCost
) {
    public static EntryAttemptResult success(Position position) {
        return new EntryAttemptResult(position, null, null, null, 0, 0, null, null, 0, 0, 0, 0);
    }

    public static EntryAttemptResult rejected(String reason, String explanation,
                                             LocalDateTime timestamp, double rawFillPrice, double availableCash,
                                             String positionSizingMode, Double positionSizeValue,
                                             double calculatedQuantity, double estimatedGrossCost,
                                             double estimatedCommission, double estimatedTotalCost) {
        return new EntryAttemptResult(null, reason, explanation, timestamp, rawFillPrice, availableCash,
                positionSizingMode, positionSizeValue, calculatedQuantity, estimatedGrossCost,
                estimatedCommission, estimatedTotalCost);
    }

    public boolean isAccepted() {
        return position != null;
    }
}
