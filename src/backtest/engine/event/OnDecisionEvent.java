package backtest.engine.event;

import backtest.engine.log.DecisionTrace;

/**
 * 진입/청산 결정 시 발생.
 */
public record OnDecisionEvent(DecisionTrace decision) implements BacktestEvent {}
