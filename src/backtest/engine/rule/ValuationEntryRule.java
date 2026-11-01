package backtest.engine.rule;

import backtest.engine.Signal;
import backtest.engine.StrategyContext;

/**
 * 기업가치 지표(PER 등) 기반 진입 규칙.
 *
 * 지표는 주가에 연동되어 봉마다 값이 변하므로, 조건이 충족되는 시점에 진입한다.
 * 예: PER <= 30 이면 매수.
 *
 * 해당 시점에 지표를 계산할 수 없으면(재무 데이터 미확보, 적자로 PER 무의미 등)
 * 진입하지 않는다 — 알 수 없는 구간에서 매수하지 않도록 보수적으로 처리한다.
 */
public final class ValuationEntryRule implements EntryRule {

    private final String metric;
    private final ConditionOperator operator;
    private final double threshold;

    public ValuationEntryRule(String metric, ConditionOperator operator, double threshold) {
        this.metric = metric;
        this.operator = operator != null ? operator : ConditionOperator.LTE;
        this.threshold = threshold;
    }

    @Override
    public Signal evaluate(StrategyContext ctx) {
        Double value = ctx.valuationMetric(metric);
        if (value == null) return Signal.HOLD;
        return ValuationRules.matches(value, operator, threshold) ? Signal.BUY : Signal.HOLD;
    }
}
