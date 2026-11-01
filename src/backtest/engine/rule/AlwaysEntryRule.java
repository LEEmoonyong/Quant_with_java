package backtest.engine.rule;

import backtest.engine.Signal;
import backtest.engine.StrategyContext;

/**
 * 항상 진입 신호를 내는 규칙. Entry Rule 없이 전략을 구성할 때 사용한다.
 * 기업가치 조건으로 선별된 종목을 매매 타이밍 조건 없이 바로 매수하는 용도.
 */
public enum AlwaysEntryRule implements EntryRule {
    INSTANCE;

    @Override
    public Signal evaluate(StrategyContext ctx) {
        return Signal.BUY;
    }
}
