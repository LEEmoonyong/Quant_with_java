package backtest.api.dto;

import backtest.builder.RuleCombineMode;
import backtest.builder.RuleDefinition;
import jakarta.validation.constraints.NotBlank;

import java.util.List;

/**
 * POST/PUT /api/strategies/user 요청.
 */
public record UserStrategyRequestDto(
        @NotBlank(message = "전략 이름은 필수입니다")
        String name,
        String description,
        List<RuleDefinition> entryRules,
        RuleCombineMode entryCombine,
        List<RuleDefinition> exitRules,
        RuleCombineMode exitCombine,
        List<RuleDefinition> filters,
        RuleCombineMode filterCombine,
        double stopLossPct,
        double takeProfitPct,
        double trailingStopPct,
        UniverseDto universe,
        List<ValuationFilterDto> valuationFilters,
        String valuationCombine,
        List<ValuationStrategyGroupDto> valuationStrategyGroups,
        List<RuleGroupDto> entryRuleGroups,
        List<RuleGroupDto> exitRuleGroups
) {
    public UserStrategyRequestDto {
        valuationCombine = (valuationCombine != null && !valuationCombine.isBlank()) ? valuationCombine : "AND";
        valuationStrategyGroups = valuationStrategyGroups != null ? valuationStrategyGroups : List.of();
        entryRuleGroups = entryRuleGroups != null ? entryRuleGroups : List.of();
        exitRuleGroups = exitRuleGroups != null ? exitRuleGroups : List.of();
    }
}
