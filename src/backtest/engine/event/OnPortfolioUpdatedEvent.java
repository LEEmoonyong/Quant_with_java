package backtest.engine.event;

/**
 * 포트폴리오(현금·포지션·자산)가 갱신되었을 때 발생.
 */
public record OnPortfolioUpdatedEvent(
        double cash,
        double equity,
        int positionCount
) implements BacktestEvent {}
