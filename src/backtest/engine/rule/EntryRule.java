package backtest.engine.rule;

import backtest.engine.StrategyContext;
import backtest.engine.Signal;

/**
 * 진입 규칙.
 * 조건이 충족되면 진입 신호(LONG/SHORT)를 반환한다.
 * 실제 신호 생성은 SignalGenerator에서 EntryRule + Filter 등을 조합해 수행한다.
 */
@FunctionalInterface
public interface EntryRule {

    /**
     * 진입 조건 평가.
     *
     * @param ctx 전략 컨텍스트
     * @return 진입 시 BUY(롱) 또는 SHORT(숏), 진입하지 않으면 HOLD
     */
    Signal evaluate(StrategyContext ctx);
}
