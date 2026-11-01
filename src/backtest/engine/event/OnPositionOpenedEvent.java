package backtest.engine.event;

import backtest.engine.Position;

/**
 * 포지션이 개설되었을 때 발생.
 */
public record OnPositionOpenedEvent(
        Position position
) implements BacktestEvent {}
