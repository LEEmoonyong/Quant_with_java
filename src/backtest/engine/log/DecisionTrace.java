package backtest.engine.log;

import java.time.LocalDateTime;

/**
 * 진입/청산 결정 추적. 진입 이유, 청산 이유, SL/TP 발동 이유.
 */
public record DecisionTrace(
        DecisionType decisionType,
        String reason,
        int barIndex,
        LocalDateTime timestamp,
        String details
) {
    public enum DecisionType {
        ENTRY_LONG,
        ENTRY_SHORT,
        EXIT_SIGNAL,
        EXIT_STOP_LOSS,
        EXIT_TAKE_PROFIT,
        EXIT_LIQUIDATION,
        EXIT_FORCE_DELIST,
        PENDING_ENTRY,
        PENDING_EXIT
    }

    public static DecisionTrace entryLong(int barIndex, LocalDateTime ts) {
        return new DecisionTrace(DecisionType.ENTRY_LONG, "SIGNAL", barIndex, ts, null);
    }

    public static DecisionTrace entryShort(int barIndex, LocalDateTime ts) {
        return new DecisionTrace(DecisionType.ENTRY_SHORT, "SIGNAL", barIndex, ts, null);
    }

    public static DecisionTrace exitSignal(int barIndex, LocalDateTime ts) {
        return new DecisionTrace(DecisionType.EXIT_SIGNAL, "SIGNAL", barIndex, ts, null);
    }

    public static DecisionTrace exitStopLoss(int barIndex, LocalDateTime ts, String details) {
        return new DecisionTrace(DecisionType.EXIT_STOP_LOSS, "STOP_LOSS", barIndex, ts, details);
    }

    public static DecisionTrace exitTakeProfit(int barIndex, LocalDateTime ts, String details) {
        return new DecisionTrace(DecisionType.EXIT_TAKE_PROFIT, "TAKE_PROFIT", barIndex, ts, details);
    }

    public static DecisionTrace exitLiquidation(int barIndex, LocalDateTime ts) {
        return new DecisionTrace(DecisionType.EXIT_LIQUIDATION, "LIQUIDATION", barIndex, ts, null);
    }

    public static DecisionTrace exitForceDelist(int barIndex, LocalDateTime ts) {
        return new DecisionTrace(DecisionType.EXIT_FORCE_DELIST, "FORCE_DELIST", barIndex, ts, null);
    }
}
