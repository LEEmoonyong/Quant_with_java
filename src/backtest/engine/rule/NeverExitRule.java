package backtest.engine.rule;

import backtest.engine.Signal;
import backtest.engine.StrategyContext;

/**
 * 청산 신호를 내지 않는 규칙. Exit Rule 없이 전략을 구성할 때 사용한다.
 * 규칙에 의한 청산만 하지 않을 뿐, 손절·익절·트레일링스탑은 리스크 설정으로 그대로 적용된다.
 */
public enum NeverExitRule implements ExitRule {
    INSTANCE;

    @Override
    public Signal evaluate(StrategyContext ctx) {
        return Signal.HOLD;
    }
}
