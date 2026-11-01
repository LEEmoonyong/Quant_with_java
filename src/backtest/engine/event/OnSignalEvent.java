package backtest.engine.event;

import backtest.engine.StrategySignal;

/**
 * 전략이 신호를 생성했을 때 발생.
 */
public record OnSignalEvent(
        StrategySignal signal,
        int barIndex
) implements BacktestEvent {}
