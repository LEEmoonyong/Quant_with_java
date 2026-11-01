package backtest.engine.event;

import backtest.engine.Bar;

/**
 * 새 봉이 처리될 때 발생.
 */
public record OnBarEvent(
        Bar bar,
        int barIndex,
        boolean isLastBar
) implements BacktestEvent {}
