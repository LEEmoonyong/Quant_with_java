package backtest.engine.log;

import java.time.LocalDateTime;

/**
 * 주문 거절 사유.
 */
public record OrderRejectionLog(
        int barIndex,
        LocalDateTime timestamp,
        RejectionReason reason,
        String details
) {
    public enum RejectionReason {
        INSUFFICIENT_CASH,
        INSUFFICIENT_VOLUME,
        ZERO_QUANTITY,
        INVALID_PROCEEDS
    }
}
