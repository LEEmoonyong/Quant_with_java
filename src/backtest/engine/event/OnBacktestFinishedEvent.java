package backtest.engine.event;

import backtest.engine.BacktestResult;

/**
 * 백테스트가 완료되었을 때 발생.
 */
public record OnBacktestFinishedEvent(
        BacktestResult result
) implements BacktestEvent {}
