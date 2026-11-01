package backtest.engine.rule;

import backtest.engine.StrategyContext;
import backtest.engine.Signal;

/**
 * 청산 규칙.
 * 포지션 보유 중 청산 조건이 충족되면 SELL(롱 청산) 또는 COVER(숏 청산)를 반환한다.
 */
@FunctionalInterface
public interface ExitRule {

    /**
     * 청산 조건 평가. 포지션이 있을 때만 호출된다.
     *
     * @param ctx 전략 컨텍스트 (position 포함)
     * @return 청산 시 SELL(롱) 또는 COVER(숏), 유지 시 HOLD
     */
    Signal evaluate(StrategyContext ctx);
}
