package backtest.engine.event;

import backtest.engine.log.OrderRejectionLog;

/**
 * 주문 거절 시 발생.
 */
public record OnOrderRejectedEvent(OrderRejectionLog rejection) implements BacktestEvent {}
