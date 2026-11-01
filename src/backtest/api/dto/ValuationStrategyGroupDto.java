package backtest.api.dto;

import java.util.List;

/**
 * 기업가치 전략 그룹 DTO. 그룹 내 AND, 그룹 간 OR.
 */
public record ValuationStrategyGroupDto(
        String id,
        String name,
        boolean enabled,
        List<ValuationFilterDto> conditions
) {
    public ValuationStrategyGroupDto {
        conditions = conditions != null ? List.copyOf(conditions) : List.of();
    }
}
