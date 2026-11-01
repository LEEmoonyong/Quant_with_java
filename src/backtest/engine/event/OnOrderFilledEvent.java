package backtest.engine.event;

import backtest.engine.Order;
import backtest.engine.StrategySignal;

/**
 * 주문이 체결되었을 때 발생.
 * entry 시 signal로 SL/TP 전달.
 */
public record OnOrderFilledEvent(
        Order order,
        boolean isEntry,
        StrategySignal signal
) implements BacktestEvent {
    public OnOrderFilledEvent(Order order, boolean isEntry) {
        this(order, isEntry, null);
    }
}
