package backtest.rule;

import backtest.engine.Signal;
import backtest.engine.StrategyContext;
import backtest.engine.rule.ConditionOperator;
import backtest.engine.rule.EntryRule;
import backtest.engine.rule.IndicatorValueHelper;

import java.util.Map;

/**
 * 지표 + 연산자 + 임계값으로 진입 조건을 평가하는 범용 규칙.
 * RSI &gt; 70, MACD crosses above 0, ROC crosses above 0 등에 사용.
 */
public final class GenericIndicatorEntryRule implements EntryRule {

    private final String indicatorType;
    private final Map<String, Object> params;
    private final ConditionOperator operator;
    private final double threshold;
    private final String maType; // CROSSOVER용: "SMA" | "EMA"
    private final int shortPeriod;
    private final int longPeriod;

    public GenericIndicatorEntryRule(String indicatorType, Map<String, Object> params,
                                     ConditionOperator operator, double threshold) {
        this(indicatorType, params, operator, threshold, null, 0, 0);
    }

    public GenericIndicatorEntryRule(String indicatorType, Map<String, Object> params,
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
        int i = ctx.currentIndex();
        if (i < 1) return Signal.HOLD;

        if (operator == ConditionOperator.CROSSOVER && shortPeriod > 0 && longPeriod > 0) {
            return evalCrossover(ctx, i);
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
        return trigger ? Signal.BUY : Signal.HOLD;
    }

    private Signal evalCrossover(StrategyContext ctx, int i) {
        double[] v = IndicatorValueHelper.getCrossoverValues(ctx, maType, shortPeriod, longPeriod, i);
        if (v == null) return Signal.HOLD;
        double fastCurr = v[0], slowCurr = v[1], fastPrev = v[2], slowPrev = v[3];
        boolean crossUp = fastPrev <= slowPrev && fastCurr > slowCurr;
        return crossUp ? Signal.BUY : Signal.HOLD;
    }
}
