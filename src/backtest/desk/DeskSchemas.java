package backtest.desk;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 에이전트 응답의 JSON 스키마.
 *
 * <h2>왜 파라미터를 맵이 아니라 배열로 받나</h2>
 *
 * <p>구조화 출력은 모든 객체에 {@code additionalProperties: false} 를 요구한다 — 즉
 * <b>키 이름이 미리 정해지지 않은 맵을 표현할 수 없다.</b> 지표 파라미터는 지표마다 이름이
 * 다르므로({@code period}, {@code oversold}, …) 맵으로는 스키마를 쓸 수 없다.
 *
 * <p>그래서 {@code [{name, value}]} 배열로 받고 {@link DeskRules} 가 맵으로 바꾼다.
 * 스키마를 포기하고 자유 형식으로 받는 것보다, 모양을 한 번 접는 편이 낫다 — 자유 형식은
 * 파싱 실패를 재시도로 때우는 코드를 부른다.
 */
final class DeskSchemas {

    private DeskSchemas() {
    }

    /** 규칙 하나. {@code condition}/{@code value} 는 지표에 따라 없을 수 있다. */
    private static Map<String, Object> ruleSchema() {
        return object(
                props(
                        entry("indicator", type("string")),
                        entry("params", array(object(
                                props(
                                        entry("name", type("string")),
                                        entry("value", type("number"))),
                                List.of("name", "value")))),
                        entry("condition", nullableType("string")),
                        entry("value", nullableType("number"))),
                List.of("indicator", "params", "condition", "value"));
    }

    /** 리서치 에이전트 — 실행 가능한 아이디어 한 건. */
    static Map<String, Object> research() {
        return object(
                props(
                        entry("title", type("string")),
                        entry("symbol", type("string")),
                        entry("thesis", type("string")),
                        entry("timeframe", type("string")),
                        entry("entryRules", array(ruleSchema())),
                        entry("exitRules", array(ruleSchema())),
                        entry("targetWeightPct", type("number")),
                        entry("horizonDays", type("integer")),
                        entry("stopLossPct", type("number")),
                        entry("takeProfitPct", type("number")),
                        entry("concerns", array(type("string")))),
                List.of("title", "symbol", "thesis", "timeframe", "entryRules", "exitRules",
                        "targetWeightPct", "horizonDays", "stopLossPct", "takeProfitPct", "concerns"));
    }

    /** 리스크 에이전트 — 판정 + 근거 + 받아들일 수 있는 최대 비중. */
    static Map<String, Object> risk() {
        return object(
                props(
                        entry("verdict", enumOf("ADVANCE", "REJECT", "HOLD")),
                        entry("summary", type("string")),
                        entry("body", type("string")),
                        entry("concerns", array(type("string"))),
                        entry("riskScore", type("number")),
                        entry("maxAcceptableWeightPct", type("number"))),
                List.of("verdict", "summary", "body", "concerns", "riskScore", "maxAcceptableWeightPct"));
    }

    /** PM 에이전트 — 현재 포트폴리오에 맞는가 + 권고 비중. */
    static Map<String, Object> portfolio() {
        return object(
                props(
                        entry("verdict", enumOf("ADVANCE", "REJECT", "HOLD")),
                        entry("summary", type("string")),
                        entry("body", type("string")),
                        entry("concerns", array(type("string"))),
                        entry("recommendedWeightPct", type("number"))),
                List.of("verdict", "summary", "body", "concerns", "recommendedWeightPct"));
    }

    // ---------------------------------------------------------------- 스키마 조립기

    private static Map<String, Object> object(Map<String, Object> properties, List<String> required) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("type", "object");
        out.put("properties", properties);
        out.put("required", required);
        // 구조화 출력이 요구한다. 빼면 스키마가 거부된다.
        out.put("additionalProperties", false);
        return out;
    }

    private static Map<String, Object> array(Map<String, Object> items) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("type", "array");
        out.put("items", items);
        return out;
    }

    private static Map<String, Object> type(String t) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("type", t);
        return out;
    }

    /** 값이 없을 수 있는 자리. {@code anyOf} 로 표현한다 — 구조화 출력이 받는 형태다. */
    private static Map<String, Object> nullableType(String t) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("anyOf", List.of(type(t), type("null")));
        return out;
    }

    private static Map<String, Object> enumOf(String... values) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("type", "string");
        out.put("enum", List.of(values));
        return out;
    }

    @SafeVarargs
    private static Map<String, Object> props(Map.Entry<String, Object>... entries) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : entries) {
            out.put(e.getKey(), e.getValue());
        }
        return out;
    }

    private static Map.Entry<String, Object> entry(String key, Object value) {
        return Map.entry(key, value);
    }
}
