package backtest.desk;

import backtest.api.export.PythonRuleExporter;
import backtest.builder.RuleCombineMode;
import backtest.builder.RuleDefinition;
import backtest.builder.UserStrategyDefinition;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 에이전트가 낸 규칙 JSON → {@link RuleDefinition}, 그리고 <b>실행 가능한지 검사</b>.
 *
 * <h2>★ 집행기로 옮길 수 없는 규칙은 여기서 막는다</h2>
 *
 * <p>리서치가 자바 엔진만 아는 규칙을 내면, 결재선을 다 지나 CIO 승인까지 받은 뒤
 * <b>전송 단계에서야</b> "옮길 수 없다"가 나온다. 그때는 사람 셋과 CIO 의 시간이 이미 들었다.
 *
 * <p>그래서 아이디어를 만드는 시점에 {@link PythonRuleExporter} 로 한 번 돌려 본다. 저쪽이
 * 거부하면 아이디어를 만들지 않는다 — 실행할 수 없는 것을 검토하지 않는 것이 규칙이다.
 */
final class DeskRules {

    private DeskRules() {
    }

    /** {@code [{indicator, params:[{name,value}], condition, value}]} → 규칙 목록. */
    static List<RuleDefinition> parse(JsonNode array, String where) {
        List<RuleDefinition> out = new ArrayList<>();
        if (array == null || !array.isArray()) {
            return out;
        }
        for (JsonNode node : array) {
            String indicator = text(node, "indicator");
            if (indicator == null || indicator.isBlank()) {
                throw new IllegalArgumentException(where + " 규칙에 indicator 가 없다");
            }
            Map<String, Object> params = new LinkedHashMap<>();
            JsonNode paramArray = node.get("params");
            if (paramArray != null && paramArray.isArray()) {
                for (JsonNode p : paramArray) {
                    String name = text(p, "name");
                    JsonNode value = p.get("value");
                    if (name == null || value == null || !value.isNumber()) {
                        continue;
                    }
                    // 정수로 떨어지면 정수로 넣는다 — period 가 14.0 이면 지표 쪽에서 갈린다.
                    params.put(name, value.canConvertToInt() && value.asDouble() == value.asInt()
                            ? (Object) value.asInt()
                            : (Object) value.asDouble());
                }
            }
            String condition = text(node, "condition");
            JsonNode valueNode = node.get("value");
            Double value = (valueNode != null && valueNode.isNumber()) ? valueNode.asDouble() : null;
            out.add(new RuleDefinition(indicator.trim().toUpperCase(), params, condition, value,
                    RuleCombineMode.AND));
        }
        return out;
    }

    /**
     * 이 규칙들이 집행기로 옮겨지는가. 안 되면 이유를 담아 던진다.
     *
     * <p>전략 정의를 임시로 만들어 내보내기를 시켜 본다. 저장하지 않는다 — 검사용이다.
     */
    static void requireExecutable(List<RuleDefinition> entry, List<RuleDefinition> exit) {
        UserStrategyDefinition probe = new UserStrategyDefinition(
                "desk-probe", "desk-probe", null,
                entry, RuleCombineMode.AND,
                exit, RuleCombineMode.AND,
                List.of(), RuleCombineMode.AND,
                0, 0, 0,
                null, null, null, null, null, null, 0L, 0L);
        try {
            PythonRuleExporter.export(probe);
        } catch (PythonRuleExporter.CannotExport e) {
            throw new IllegalArgumentException(
                    "이 규칙은 집행기로 옮길 수 없어 아이디어로 받지 않는다: " + String.join(" / ", e.reasons())
                            + " — 실행할 수 없는 것을 결재선에 올리지 않는다.");
        } catch (RuntimeException e) {
            throw new IllegalArgumentException(
                    "규칙을 해석하지 못했다: " + e.getMessage()
                            + " — 지표 이름과 파라미터가 자바 엔진이 아는 것인지 확인할 것.");
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode v = node.get(field);
        return (v == null || v.isNull()) ? null : v.asText();
    }
}
