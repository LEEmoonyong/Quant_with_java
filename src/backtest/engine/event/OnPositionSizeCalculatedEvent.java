package backtest.engine.event;

import backtest.engine.log.PositionSizeCalcLog;

/**
 * 포지션 크기 계산 완료 시 발생.
 */
public record OnPositionSizeCalculatedEvent(PositionSizeCalcLog log) implements BacktestEvent {}
