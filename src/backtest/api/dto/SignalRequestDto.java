package backtest.api.dto;

import jakarta.validation.constraints.NotBlank;

import java.util.List;

/**
 * 시그널 생성/수정 요청.
 */
public record SignalRequestDto(
        @NotBlank(message = "시그널 이름은 필수입니다.")
        String name,
        String description,
        List<ValuationStrategyGroupDto> valuationStrategyGroups,
        List<RuleGroupDto> entryRuleGroups
) {
    public SignalRequestDto {
        valuationStrategyGroups = valuationStrategyGroups != null ? List.copyOf(valuationStrategyGroups) : List.of();
        entryRuleGroups = entryRuleGroups != null ? List.copyOf(entryRuleGroups) : List.of();
    }
}
