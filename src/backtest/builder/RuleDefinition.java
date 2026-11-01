package backtest.builder;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Map;

/**
 * UI/JSON에서 정의하는 단일 Rule.
 * indicator + params + condition 조합.
 * combineMode: 이 규칙이 이전 규칙들과 어떻게 결합되는지 (두 번째 규칙부터 사용).
 */
public record RuleDefinition(
        String indicator,
        Map<String, Object> params,
        String condition,
        Double value,
        @JsonProperty(required = false) RuleCombineMode combineMode
) {
    public RuleDefinition {
        params = params != null ? Map.copyOf(params) : Map.of();
    }

    public RuleDefinition(String indicator, Map<String, Object> params, String condition) {
        this(indicator, params, condition, null, null);
    }

    public RuleDefinition(String indicator, Map<String, Object> params, String condition, Double value) {
        this(indicator, params, condition, value, null);
    }

    public double valueOrDefault(double defaultValue) {
        return value != null ? value : defaultValue;
    }
}
