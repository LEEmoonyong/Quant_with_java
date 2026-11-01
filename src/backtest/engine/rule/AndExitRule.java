package backtest.engine.rule;

import backtest.engine.Signal;
import backtest.engine.StrategyContext;

import java.util.List;

/**
 * 여러 ExitRule이 모두 청산 신호를 내면 해당 신호 반환.
 * (드물게 사용 - 보통 OrExitRule 사용)
 */
public final class AndExitRule implements ExitRule {

    private final List<ExitRule> rules;

    public AndExitRule(List<ExitRule> rules) {
        this.rules = rules != null ? List.copyOf(rules) : List.of();
    }

    @Override
    public Signal evaluate(StrategyContext ctx) {
        if (rules.isEmpty()) return Signal.HOLD;
        Signal first = null;
        for (ExitRule r : rules) {
            Signal s = r.evaluate(ctx);
            if (s == Signal.HOLD) return Signal.HOLD;
            if (first == null) first = s;
            else if (first != s) return Signal.HOLD;
        }
        return first != null ? first : Signal.HOLD;
    }
}
