package backtest.rule;

import backtest.engine.StrategyContext;
import backtest.engine.rule.ConditionOperator;
import backtest.engine.rule.Filter;
import backtest.engine.rule.IndicatorValueHelper;

import java.util.Map;

/**
 * 지표 + 연산자 + 임계값으로 진입을 허용/차단하는 범용 필터.
 *
 * <p>예: {@code TALIB:ADX > 25} 인 구간에서만 진입.
 *
 * <p>지표를 아직 계산할 수 없는 워밍업 구간(값이 NaN)에서는 <b>차단</b>한다.
 * 필터는 "조건이 충족될 때만 진입"이라는 뜻이므로, 확인할 수 없으면 통과시키지 않는 쪽이 안전하다.
 */
public final class GenericIndicatorFilter implements Filter {

    private final String indicatorType;
    private final Map<String, Object> params;
    private final ConditionOperator operator;
    private final double threshold;

    public GenericIndicatorFilter(String indicatorType, Map<String, Object> params,
                                  ConditionOperator operator, double threshold) {
        this.indicatorType = indicatorType;
        this.params = params != null ? Map.copyOf(params) : Map.of();
        this.operator = operator != null ? operator : ConditionOperator.GT;
        this.threshold = threshold;
    }

    @Override
    public boolean allow(StrategyContext ctx) {
        int i = ctx.currentIndex();
        double curr = IndicatorValueHelper.getValue(ctx, indicatorType, params, i);
        if (Double.isNaN(curr)) return false;

        return switch (operator) {
            case LT -> curr < threshold;
            case GTE -> curr >= threshold;
            case LTE -> curr <= threshold;
            case CROSSES_ABOVE, CROSSES_BELOW -> {
                if (i < 1) yield false;
                double prev = IndicatorValueHelper.getValue(ctx, indicatorType, params, i - 1);
                if (Double.isNaN(prev)) yield false;
                yield operator == ConditionOperator.CROSSES_BELOW
                        ? (prev > threshold && curr <= threshold)
                        : (prev < threshold && curr >= threshold);
            }
            // 필터는 "지금 이 조건인가"를 묻는 자리라 크로스 계열 외에는 GT 로 본다.
            default -> curr > threshold;
        };
    }
}
