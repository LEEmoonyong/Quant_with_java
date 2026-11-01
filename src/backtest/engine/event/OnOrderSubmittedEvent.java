package backtest.engine.event;

import backtest.engine.Order;

/**
 * 주문이 제출되었을 때 발생.
 */
public record OnOrderSubmittedEvent(
        Order order,
        boolean isEntry
) implements BacktestEvent {}
