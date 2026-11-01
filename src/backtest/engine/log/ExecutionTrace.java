package backtest.engine.log;

import backtest.engine.Order;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 주문 실행 추적. 주문 제출/체결/거절 등.
 */
public record ExecutionTrace(
        TraceType traceType,
        int barIndex,
        LocalDateTime timestamp,
        Order order,
        boolean isEntry,
        Map<String, Object> details
) {
    public enum TraceType {
        ORDER_SUBMITTED,
        ORDER_FILLED,
        ORDER_REJECTED
    }

    public static ExecutionTrace submitted(int barIndex, LocalDateTime ts, Order order, boolean isEntry) {
        return new ExecutionTrace(TraceType.ORDER_SUBMITTED, barIndex, ts, order, isEntry, Map.of());
    }

    public static ExecutionTrace filled(int barIndex, LocalDateTime ts, Order order, boolean isEntry) {
        return new ExecutionTrace(TraceType.ORDER_FILLED, barIndex, ts, order, isEntry, Map.of());
    }

    public static ExecutionTrace rejected(int barIndex, LocalDateTime ts, OrderRejectionLog.RejectionReason reason, String details) {
        return new ExecutionTrace(TraceType.ORDER_REJECTED, barIndex, ts, null, false,
                Map.of("reason", reason.name(), "details", details != null ? details : ""));
    }
}
