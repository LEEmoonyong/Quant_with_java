package backtest.api.dto;

import backtest.builder.RuleDefinition;

import java.util.List;

/**
 * 규칙 그룹 DTO (그룹 내 AND, 그룹 간 OR).
 */
public record RuleGroupDto(
        String id,
        String name,
        boolean enabled,
        List<RuleDefinition> conditions
) {
    public RuleGroupDto {
        conditions = conditions != null ? List.copyOf(conditions) : List.of();
    }
}
