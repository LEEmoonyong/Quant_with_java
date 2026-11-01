package backtest.engine.rule;

import backtest.engine.Signal;
import backtest.engine.StrategyContext;

/**
 * 기업가치 지표(PER 등) 기반 청산 규칙.
 * 예: PER >= 40 이면 고평가로 보고 매도.
 *
 * 지표를 계산할 수 없으면 청산하지 않는다(포지션 유지).
 */
public final class ValuationExitRule implements ExitRule {

    private final String metric;
    private final ConditionOperator operator;
    private final double threshold;

    public ValuationExitRule(String metric, ConditionOperator operator, double threshold) {
        this.metric = metric;
        this.operator = operator != null ? operator : ConditionOperator.GTE;
        this.threshold = threshold;
    }

    @Override
    public Signal evaluate(StrategyContext ctx) {
        Double value = ctx.valuationMetric(metric);
        if (value == null) return Signal.HOLD;
        return ValuationRules.matches(value, operator, threshold) ? Signal.SELL : Signal.HOLD;
    }
}
