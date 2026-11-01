package backtest.engine.log;

import java.time.LocalDateTime;

/**
 * 자산 변화 이유.
 */
public record AssetChangeLog(
        int barIndex,
        LocalDateTime timestamp,
        AssetChangeReason reason,
        double cashBefore,
        double cashAfter,
        double equityBefore,
        double equityAfter,
        double delta,
        String details
) {
    public enum AssetChangeReason {
        ENTRY_COST,
        EXIT_PROCEEDS,
        FEE,
        BORROW_FEE
    }
}
