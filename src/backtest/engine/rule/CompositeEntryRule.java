package backtest.engine.rule;

import backtest.engine.Signal;
import backtest.engine.StrategyContext;

import java.util.List;

/**
 * 여러 EntryRule을 AND 또는 OR로 조합.
 */
public final class CompositeEntryRule implements EntryRule {

    private final List<EntryRule> rules;
    private final boolean andMode;

    public CompositeEntryRule(List<EntryRule> rules, boolean andMode) {
        this.rules = rules != null ? List.copyOf(rules) : List.of();
        this.andMode = andMode;
    }

    @Override
    public Signal evaluate(StrategyContext ctx) {
        if (rules.isEmpty()) return Signal.HOLD;
        if (andMode) {
            Signal first = null;
            for (EntryRule r : rules) {
                Signal s = r.evaluate(ctx);
                if (s == Signal.HOLD) return Signal.HOLD;
                if (first == null) first = s;
                else if (first != s) return Signal.HOLD; // conflicting signals
            }
            return first != null ? first : Signal.HOLD;
        } else {
            for (EntryRule r : rules) {
                Signal s = r.evaluate(ctx);
                if (s != Signal.HOLD) return s;
            }
            return Signal.HOLD;
        }
    }
}
