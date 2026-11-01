package backtest.engine.rule;

import backtest.engine.StrategyContext;

/**
 * 항상 통과하는 필터. 필터 없이 전략을 구성할 때 사용한다.
 */
public enum PassThroughFilter implements Filter {
    INSTANCE;

    @Override
    public boolean allow(StrategyContext ctx) {
        return true;
    }
}
