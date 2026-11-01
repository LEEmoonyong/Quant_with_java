package backtest.rule;

import backtest.engine.Signal;
import backtest.engine.StrategyContext;
import backtest.engine.rule.ConditionOperator;
import backtest.engine.rule.ExitRule;
import backtest.engine.rule.IndicatorValueHelper;

import java.util.Map;

/**
 * 지표 + 연산자 + 임계값으로 청산 조건을 평가하는 범용 규칙.
 * RSI &gt; 70, MACD crosses below 0, Price closes below SMA 등에 사용.
 */
public final class GenericIndicatorExitRule implements ExitRule {

    private final String indicatorType;
    private final Map<String, Object> params;
    private final ConditionOperator operator;
    private final double threshold;
    private final String maType;
    private final int shortPeriod;
    private final int longPeriod;

    public GenericIndicatorExitRule(String indicatorType, Map<String, Object> params,
                                    ConditionOperator operator, double threshold) {
        this(indicatorType, params, operator, threshold, null, 0, 0);
    }

    public GenericIndicatorExitRule(String indicatorType, Map<String, Object> params,
                                    ConditionOperator operator, double threshold,
                                    String maType, int shortPeriod, int longPeriod) {
        this.indicatorType = indicatorType;
        this.params = params != null ? Map.copyOf(params) : Map.of();
        this.operator = operator;
        this.threshold = threshold;
        this.maType = maType != null ? maType : "SMA";
        this.shortPeriod = shortPeriod;
        this.longPeriod = longPeriod;
    }

    @Override
    public Signal evaluate(StrategyContext ctx) {
        if (!ctx.hasPosition()) return Signal.HOLD;
        int i = ctx.currentIndex();
        if (i < 1) return Signal.HOLD;

        if (operator == ConditionOperator.CROSSUNDER && shortPeriod > 0 && longPeriod > 0) {
            return evalCrossunder(ctx, i);
        }

        double curr = IndicatorValueHelper.getValue(ctx, indicatorType, params, i);
        double prev = IndicatorValueHelper.getValue(ctx, indicatorType, params, i - 1);
        if (Double.isNaN(curr) || Double.isNaN(prev)) return Signal.HOLD;

        boolean trigger = switch (operator) {
            case GT -> curr > threshold;
            case LT -> curr < threshold;
            case GTE -> curr >= threshold;
            case LTE -> curr <= threshold;
            case CROSSES_ABOVE -> prev < threshold && curr >= threshold;
            case CROSSES_BELOW -> prev > threshold && curr <= threshold;
            default -> false;
        };
        return trigger ? Signal.SELL : Signal.HOLD;
    }

    private Signal evalCrossunder(StrategyContext ctx, int i) {
        double[] v = IndicatorValueHelper.getCrossoverValues(ctx, maType, shortPeriod, longPeriod, i);
        if (v == null) return Signal.HOLD;
        double fastCurr = v[0], slowCurr = v[1], fastPrev = v[2], slowPrev = v[3];
        boolean crossDown = fastPrev >= slowPrev && fastCurr < slowCurr;
        return crossDown ? Signal.SELL : Signal.HOLD;
    }
}
