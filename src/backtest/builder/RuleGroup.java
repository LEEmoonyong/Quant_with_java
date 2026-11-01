package backtest.builder;

import java.util.List;

/**
 * 규칙 그룹 (그룹 내 AND, 그룹 간 OR).
 * enabled가 null이면 true로 간주 (JSON 누락 시 그룹 비활성화 방지).
 */
public record RuleGroup(
        String id,
        String name,
        Boolean enabled,
        List<RuleDefinition> conditions
) {
    public RuleGroup {
        conditions = conditions != null ? List.copyOf(conditions) : List.of();
    }

    public boolean isEnabled() {
        return enabled == null || Boolean.TRUE.equals(enabled);
    }
}
