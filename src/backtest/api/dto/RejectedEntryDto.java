package backtest.api.dto;

import java.time.LocalDateTime;

/**
 * 진입 시도 거부 내역 (자본/사이징 진단용).
 */
public record RejectedEntryDto(
        String timestamp,
        double rawFillPrice,
        double availableCash,
        String positionSizingMode,
        Double positionSizeValue,
        double calculatedQuantity,
        double estimatedGrossCost,
        double estimatedCommission,
        double estimatedTotalCost,
        String rejectedReason,
        String explanation
) {}
