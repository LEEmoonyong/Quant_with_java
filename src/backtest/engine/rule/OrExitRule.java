package backtest.engine.rule;

import backtest.engine.Signal;
import backtest.engine.StrategyContext;

import java.util.List;

/**
 * 여러 ExitRule 중 하나라도 청산 신호를 내면 해당 신호 반환.
 */
public final class OrExitRule implements ExitRule {

    private final List<ExitRule> rules;

    public OrExitRule(List<ExitRule> rules) {
        this.rules = rules != null ? List.copyOf(rules) : List.of();
    }

    public OrExitRule(ExitRule... rules) {
        this.rules = List.of(rules);
    }

    @Override
    public Signal evaluate(StrategyContext ctx) {
        for (ExitRule r : rules) {
            Signal s = r.evaluate(ctx);
            if (s != Signal.HOLD) return s;
        }
        return Signal.HOLD;
    }
}
