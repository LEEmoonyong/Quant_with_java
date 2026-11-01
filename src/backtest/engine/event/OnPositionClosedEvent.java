package backtest.engine.event;

import backtest.engine.Trade;

/**
 * 포지션이 청산되었을 때 발생.
 */
public record OnPositionClosedEvent(
        Trade trade
) implements BacktestEvent {}
