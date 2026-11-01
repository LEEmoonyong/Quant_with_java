package backtest.builder;

import java.util.List;

/**
 * 기업가치 전략 그룹. 그룹 내 AND, 그룹 간 OR.
 */
public record ValuationStrategyGroup(
        String id,
        String name,
        boolean enabled,
        List<ValuationFilter> conditions
) {
    public ValuationStrategyGroup {
        conditions = conditions != null ? List.copyOf(conditions) : List.of();
    }
}
