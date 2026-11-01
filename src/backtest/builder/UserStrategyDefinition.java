package backtest.builder;

import java.util.List;

/**
 * Strategy Builder에서 생성·저장하는 전략 정의.
 * JSON 직렬화 가능. universe/valuationFilters/valuationStrategyGroups/entryRuleGroups/exitRuleGroups는 하위호환 위해 null 허용.
 */
public record UserStrategyDefinition(
        String id,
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
        Universe universe,
        List<ValuationFilter> valuationFilters,
        String valuationCombine,
        List<ValuationStrategyGroup> valuationStrategyGroups,
        List<RuleGroup> entryRuleGroups,
        List<RuleGroup> exitRuleGroups,
        long createdAt,
        long updatedAt
) {
    public UserStrategyDefinition {
        entryRules = entryRules != null ? List.copyOf(entryRules) : List.of();
        exitRules = exitRules != null ? List.copyOf(exitRules) : List.of();
        filters = filters != null ? List.copyOf(filters) : List.of();
        entryCombine = entryCombine != null ? entryCombine : RuleCombineMode.AND;
        exitCombine = exitCombine != null ? exitCombine : RuleCombineMode.OR;
        filterCombine = filterCombine != null ? filterCombine : RuleCombineMode.AND;
        valuationFilters = valuationFilters != null ? List.copyOf(valuationFilters) : List.of();
        valuationCombine = (valuationCombine != null && !valuationCombine.isBlank()) ? valuationCombine : "AND";
        valuationStrategyGroups = valuationStrategyGroups != null ? List.copyOf(valuationStrategyGroups) : List.of();
        entryRuleGroups = entryRuleGroups != null ? List.copyOf(entryRuleGroups) : List.of();
        exitRuleGroups = exitRuleGroups != null ? List.copyOf(exitRuleGroups) : List.of();
    }

    public Universe universeOrAll() {
        return universe != null ? universe : Universe.all();
    }

    /** 그룹 구조가 있으면 true */
    public boolean hasEntryRuleGroups() {
        return entryRuleGroups != null && !entryRuleGroups.isEmpty();
    }

    public boolean hasExitRuleGroups() {
        return exitRuleGroups != null && !exitRuleGroups.isEmpty();
    }

    /** 기업가치 전략 그룹이 있으면 true (그룹 간 OR, 그룹 내 AND 적용) */
    public boolean hasValuationStrategyGroups() {
        return valuationStrategyGroups != null && !valuationStrategyGroups.isEmpty();
    }
}
