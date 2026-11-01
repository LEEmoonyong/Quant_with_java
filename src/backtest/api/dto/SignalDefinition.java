package backtest.api.dto;

import java.util.List;

/**
 * 시그널 정의. 전략과 달리 유니버스/리스크 관리가 없고,
 * 기업가치(valuationStrategyGroups)와 진입 규칙(entryRuleGroups)만으로 매수 신호를 정의한다.
 *
 * 저장 위치: signals/{id}.json (Jackson 직렬화)
 */
public record SignalDefinition(
        String id,
        String name,
        String description,
        List<ValuationStrategyGroupDto> valuationStrategyGroups,
        List<RuleGroupDto> entryRuleGroups,
        String createdAt,
        String updatedAt
) {
    public SignalDefinition {
        valuationStrategyGroups = valuationStrategyGroups != null ? List.copyOf(valuationStrategyGroups) : List.of();
        entryRuleGroups = entryRuleGroups != null ? List.copyOf(entryRuleGroups) : List.of();
    }
}
