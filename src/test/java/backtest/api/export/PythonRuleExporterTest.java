package backtest.api.export;

import backtest.builder.RuleCombineMode;
import backtest.builder.RuleDefinition;
import backtest.builder.RuleGroup;
import backtest.builder.UserStrategyDefinition;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 자바 규칙 → 파이썬 규칙 JSON 변환 검증.
 *
 * <p>기대값은 파이썬 쪽 계약({@code qus.core.strategy.rules} 파서와
 * {@code tests/unit/test_java_parity.py} 의 CASES)에서 왔다. 이 JSON 을 사용자가
 * 파이썬에 붙여넣으면 저쪽이 자기 전략과 대조하므로, 모양이 어긋나면 대조 자체가 안 된다.
 */
class PythonRuleExporterTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static RuleDefinition rule(String indicator, Map<String, Object> params) {
        return new RuleDefinition(indicator, params, null, null, null);
    }

    private static RuleDefinition rule(String indicator, Map<String, Object> params,
                                       String condition, Double value) {
        return new RuleDefinition(indicator, params, condition, value, null);
    }

    private static UserStrategyDefinition strategy(List<RuleDefinition> entry, List<RuleDefinition> exit) {
        return strategy(entry, exit, List.of());
    }

    private static UserStrategyDefinition strategy(List<RuleDefinition> entry, List<RuleDefinition> exit,
                                                   List<RuleDefinition> filters) {
        return new UserStrategyDefinition(
                "s1", "테스트 전략", null,
                entry, RuleCombineMode.AND,
                exit, RuleCombineMode.AND,
                filters, RuleCombineMode.AND,
                0, 0, 0,
                null, null, null, null, null, null, 0L, 0L);
    }

    /** 진입 조건 1개짜리 전략을 만들어 그 조건의 JSON 을 돌려준다. */
    private static JsonNode entryJson(String indicator, Map<String, Object> params) {
        return entryJson(rule(indicator, params), 0);
    }

    private static JsonNode entryJson(RuleDefinition r, int index) {
        var result = PythonRuleExporter.export(strategy(List.of(r), List.of()));
        return MAPPER.valueToTree(result.rules()).get("entry").get(index);
    }

    private static JsonNode exitJson(String indicator, Map<String, Object> params) {
        var result = PythonRuleExporter.export(strategy(List.of(), List.of(rule(indicator, params))));
        return MAPPER.valueToTree(result.rules()).get("exit").get(0);
    }

    private static String json(Object o) {
        return MAPPER.valueToTree(o).toString();
    }

    // ================================================================

    @Nested
    @DisplayName("전체 모양")
    class Shape {

        @Test
        @DisplayName("명령서의 예시와 같은 모양의 JSON 이 나온다")
        void matchesSpecExample() throws Exception {
            // 되돌림을 끄면 자바가 rsi <= oversold 하나만 본다 (RsiOversoldEntryRule 의 inOversold).
            var result = PythonRuleExporter.export(strategy(
                    List.of(rule("RSI", Map.of("period", 14, "oversold", 30, "requireRebound", false))),
                    List.of()));

            String expected = """
                    {"entry":[{"left":{"kind":"indicator","name":"rsi","args":{"period":14}},\
                    "op":"<=","right":{"kind":"const","value":30}}],"exit":[]}""";
            assertEquals(MAPPER.readTree(expected), MAPPER.valueToTree(result.rules()));
        }

        @Test
        @DisplayName("규칙이 없으면 빈 묶음 두 개")
        void emptyStrategy() {
            var result = PythonRuleExporter.export(strategy(List.of(), List.of()));
            assertEquals("{\"entry\":[],\"exit\":[]}", json(result.rules()));
        }
    }

    @Nested
    @DisplayName("★ 자바가 실제로 보는 조건을 그대로 옮긴다")
    class FaithfulToJava {

        @Test
        @DisplayName("RSI 진입은 기본이 '되돌림'이라 조건이 둘이다")
        void rsiReboundIsNotJustBelow30() {
            // RsiOversoldEntryRule(requireRebound=true) 는
            //   prevRsi <= oversold AND rsi > oversold AND rsi < overbought
            // 를 본다. "rsi < 30" 한 줄로 적으면 자바가 사지 않는 자리에서 파이썬이 산다.
            var result = PythonRuleExporter.export(strategy(
                    List.of(rule("RSI", Map.of("period", 14, "oversold", 30, "overbought", 70))),
                    List.of()));
            JsonNode entry = MAPPER.valueToTree(result.rules()).get("entry");

            assertEquals(2, entry.size(), "되돌림 조건이 빠지면 안 된다");
            assertEquals("cross_above", entry.get(0).get("op").asText());
            assertEquals(30, entry.get(0).get("right").get("value").asInt());
            assertEquals("<", entry.get(1).get("op").asText());
            assertEquals(70, entry.get(1).get("right").get("value").asInt());
        }

        @Test
        @DisplayName("되돌림을 끄면 rsi <= oversold 한 줄")
        void rsiWithoutRebound() {
            var result = PythonRuleExporter.export(strategy(
                    List.of(rule("RSI", Map.of("period", 14, "oversold", 30, "requireRebound", false))),
                    List.of()));
            JsonNode entry = MAPPER.valueToTree(result.rules()).get("entry");

            assertEquals(1, entry.size());
            assertEquals("<=", entry.get(0).get("op").asText(), "자바는 <= 로 판정한다");
        }

        @Test
        @DisplayName("종가 돌파는 '저항선이 낮아지지 않았을 것'도 함께 본다")
        void breakoutChecksResistanceDidNotDrop() {
            var result = PythonRuleExporter.export(strategy(
                    List.of(rule("BREAKOUT", Map.of("lookbackPeriod", 20, "useCloseOnly", true))),
                    List.of()));
            JsonNode entry = MAPPER.valueToTree(result.rules()).get("entry");

            assertEquals(2, entry.size(), "BreakoutEntryRule 은 resistance >= prevResistance 도 본다");
            assertEquals("close", entry.get(0).get("left").get("name").asText());
            // highest(20) >= highest(21) — 한 봉 더 긴 구간의 최고가와 같아야 한다는 뜻
            assertEquals(20, entry.get(1).get("left").get("args").get("period").asInt());
            assertEquals(">=", entry.get(1).get("op").asText());
            assertEquals(21, entry.get(1).get("right").get("args").get("period").asInt());
        }

        @Test
        @DisplayName("확인폭은 자바처럼 1+pct 로 곱한다 (100 으로 나누지 않는다)")
        void breakoutConfirmPctIsNotDividedBy100() {
            JsonNode c = entryJson("BREAKOUT",
                    Map.of("lookbackPeriod", 20, "breakoutConfirmPct", 0.5, "useCloseOnly", false));

            assertEquals(">=", c.get("op").asText(), "자바는 >= 로 본다");
            assertEquals(1.5, c.get("right").get("mult").asDouble(), 1e-9,
                    "자바가 resistance*(1+0.5) 로 계산하므로 1.005 가 아니라 1.5 다");
        }

        @Test
        @DisplayName("RSI 청산은 > 가 아니라 >= 다")
        void rsiOverboughtUsesGte() {
            assertEquals(">=", exitJson("RSI_OVERBOUGHT_EXIT", Map.of("period", 14, "overbought", 70))
                    .get("op").asText());
        }

        @Test
        @DisplayName("STOCH_OVERBOUGHT_CROSS 는 80 이 아니라 %D 와 비교한다")
        void stochOverboughtComparesWithD() {
            JsonNode c = exitJson("STOCH_OVERBOUGHT_CROSS", Map.of("kPeriod", 14, "dPeriod", 3));

            assertEquals("stoch.k", c.get("left").get("name").asText());
            assertEquals("cross_below", c.get("op").asText());
            assertEquals("stoch.d", c.get("right").get("name").asText(),
                    "자바는 STOCH_K_MINUS_D 가 0 을 하향 돌파하는지를 본다");
        }

        @Test
        @DisplayName("PRICE_CLOSES_BELOW_SMA 는 돌파가 아니라 단순 비교다")
        void priceBelowSmaIsPlainComparison() {
            assertEquals("<", exitJson("PRICE_CLOSES_BELOW_SMA", Map.of("period", 20)).get("op").asText(),
                    "자바 RuleEngine 이 LT 를 넘긴다");
        }
    }

    @Nested
    @DisplayName("★ 이름과 기준값이 다른 규칙")
    class Tricky {

        @Test
        @DisplayName("CCI_CROSSES_ABOVE_100 의 기준값은 -100 이다")
        void cciAbove100UsesMinus100() {
            JsonNode c = entryJson("CCI_CROSSES_ABOVE_100", Map.of("period", 14));

            assertEquals("cross_above", c.get("op").asText());
            assertEquals(-100, c.get("right").get("value").asInt(),
                    "이름은 100 이지만 자바 RuleEngine 이 -100 을 넘긴다");
            assertEquals("talib", c.get("left").get("kind").asText());
            assertEquals("CCI", c.get("left").get("name").asText());
            assertEquals(14, c.get("left").get("args").get("timeperiod").asInt());
        }

        @Test
        @DisplayName("CCI_CROSSES_ABOVE_ZERO 는 0 이다")
        void cciAboveZero() {
            assertEquals(0, entryJson("CCI_CROSSES_ABOVE_ZERO", Map.of("period", 20))
                    .get("right").get("value").asInt());
        }
    }

    @Nested
    @DisplayName("★ offset · mult 은 args 밖이다")
    class OffsetAndMult {

        @Test
        @DisplayName("OBV_RISING — offset 이 피연산자 최상위에 있다")
        void obvRising() {
            JsonNode c = entryJson("OBV_RISING", Map.of("lookbackPeriod", 5));
            JsonNode right = c.get("right");

            assertEquals(5, right.get("offset").asInt());
            assertTrue(right.get("args") == null || right.get("args").get("offset") == null,
                    "offset 이 args 안에 있으면 파이썬이 '모르는 인자'로 거부한다");
            assertEquals("talib", right.get("kind").asText());
            assertEquals("OBV", right.get("name").asText());
        }

        @Test
        @DisplayName("ATR_RATIO — offset 과 mult 이 함께, 둘 다 args 밖")
        void atrRatio() {
            JsonNode c = entryJson("ATR_EXPANSION_BREAKOUT",
                    Map.of("period", 14, "lookbackPeriod", 10, "expansionRatio", 1.5));
            JsonNode right = c.get("right");

            assertEquals(">", c.get("op").asText());
            assertEquals(10, right.get("offset").asInt());
            assertEquals(1.5, right.get("mult").asDouble(), 1e-9);
            assertEquals(14, right.get("args").get("period").asInt());
            assertEquals(1, right.get("args").size(), "args 에는 period 만 있어야 한다");
        }

        @Test
        @DisplayName("VOLUME_SPIKE — mult 이 args 밖, 구간은 avg_volume")
        void volumeSpike() {
            JsonNode c = entryJson("VOLUME_SPIKE_BREAKOUT",
                    Map.of("lookbackPeriod", 20, "minRatio", 1.5));

            assertEquals("volume", c.get("left").get("name").asText());
            assertEquals(">=", c.get("op").asText());
            assertEquals("window", c.get("right").get("kind").asText());
            assertEquals("avg_volume", c.get("right").get("name").asText());
            assertEquals(20, c.get("right").get("args").get("period").asInt());
            assertEquals(1.5, c.get("right").get("mult").asDouble(), 1e-9);
        }

        @Test
        @DisplayName("offset 이 0 이면 아예 적지 않는다")
        void zeroOffsetOmitted() {
            JsonNode c = entryJson("BREAKOUT", Map.of("lookbackPeriod", 20));
            assertTrue(c.get("right").get("offset") == null, "0 은 파이썬 기본값이라 적을 필요가 없다");
            assertTrue(c.get("right").get("mult") == null, "배수 1 도 마찬가지");
        }
    }

    @Nested
    @DisplayName("★ 차이 지표는 두 피연산자 비교로 편다")
    class DifferenceIndicators {

        @Test
        @DisplayName("CLOSE_MINUS_SMA — close 와 sma 를 직접 비교한다")
        void priceVsSma() {
            JsonNode c = entryJson("PRICE_CROSSES_ABOVE_SMA", Map.of("period", 20));

            assertEquals("price", c.get("left").get("kind").asText());
            assertEquals("close", c.get("left").get("name").asText());
            assertEquals("cross_above", c.get("op").asText());
            assertEquals("indicator", c.get("right").get("kind").asText());
            assertEquals("sma", c.get("right").get("name").asText());
            assertEquals(20, c.get("right").get("args").get("period").asInt());
        }

        @Test
        @DisplayName("MACD_HISTOGRAM — macd.line 과 macd.signal 비교")
        void macdHistogram() {
            JsonNode c = entryJson("MACD_CROSSES_ABOVE_SIGNAL",
                    Map.of("fastPeriod", 12, "slowPeriod", 26, "signalPeriod", 9));

            assertEquals("macd.line", c.get("left").get("name").asText());
            assertEquals("cross_above", c.get("op").asText());
            assertEquals("macd.signal", c.get("right").get("name").asText());
            assertEquals(12, c.get("left").get("args").get("fast").asInt());
            assertEquals(26, c.get("left").get("args").get("slow").asInt());
            assertEquals(9, c.get("left").get("args").get("signal").asInt());
        }

        @Test
        @DisplayName("STOCH_K_MINUS_D — stoch.k 와 stoch.d 비교")
        void stochKvsD() {
            JsonNode c = entryJson("STOCH_K_CROSSES_ABOVE_D", Map.of("kPeriod", 14, "dPeriod", 3));

            assertEquals("stoch.k", c.get("left").get("name").asText());
            assertEquals("stoch.d", c.get("right").get("name").asText());
            assertEquals(14, c.get("left").get("args").get("fastk").asInt());
            assertEquals(3, c.get("left").get("args").get("slowk").asInt());
            assertEquals(3, c.get("left").get("args").get("slowd").asInt());
        }

        @Test
        @DisplayName("EMA_FAST_MINUS_SLOW — ema 두 개 비교")
        void emaAlign() {
            JsonNode c = entryJson("EMA_50_200_ALIGN", Map.of("shortPeriod", 50, "longPeriod", 200));

            assertEquals(50, c.get("left").get("args").get("period").asInt());
            assertEquals(">", c.get("op").asText());
            assertEquals(200, c.get("right").get("args").get("period").asInt());
        }
    }

    @Nested
    @DisplayName("★ 보호 청산은 JSON 에 넣지 않는다")
    class ProtectiveExits {

        @Test
        @DisplayName("손절·익절·트레일링·보유기간은 규칙이 아니라 티커 설정")
        void notInRules() {
            var result = PythonRuleExporter.export(strategy(List.of(), List.of(
                    rule("STOP_LOSS", Map.of(), null, 5.0),
                    rule("TAKE_PROFIT", Map.of(), null, 15.0),
                    rule("TRAILING_STOP", Map.of(), null, 3.0),
                    rule("MAX_BARS_HOLDING", Map.of("maxBars", 20)))));

            assertEquals("{\"entry\":[],\"exit\":[]}", json(result.rules()),
                    "넣으면 파이썬이 '모르는 지표'로 거부한다");

            Map<String, Number> settings = result.protectiveExits().stream().collect(
                    java.util.stream.Collectors.toMap(
                            PythonRuleExporter.ProtectiveExit::pythonSetting,
                            PythonRuleExporter.ProtectiveExit::value));
            assertEquals(5, settings.get("stop_pct").intValue());
            assertEquals(15, settings.get("take_profit_pct").intValue());
            assertEquals(3, settings.get("trailing_pct").intValue());
            assertEquals(20, settings.get("max_bars_held").intValue());
        }

        @Test
        @DisplayName("ATR 계열은 배수와 기간을 함께 알려 준다")
        void atrExits() {
            var result = PythonRuleExporter.export(strategy(List.of(), List.of(
                    rule("ATR_TRAILING_STOP", Map.of("atrPeriod", 14, "atrMultiplier", 2.5)))));

            assertEquals("{\"entry\":[],\"exit\":[]}", json(result.rules()));
            Map<String, Number> settings = result.protectiveExits().stream().collect(
                    java.util.stream.Collectors.toMap(
                            PythonRuleExporter.ProtectiveExit::pythonSetting,
                            PythonRuleExporter.ProtectiveExit::value));
            assertEquals(2.5, settings.get("atr_trailing_mult").doubleValue(), 1e-9);
            assertEquals(14, settings.get("atr_period").intValue());
        }

        @Test
        @DisplayName("보호 청산만 있으면 규칙 청산은 비고 진입만 남는다")
        void protectiveOnlyKeepsEntry() {
            var result = PythonRuleExporter.export(strategy(
                    List.of(rule("ADX_TREND_STRENGTH", Map.of("period", 14, "threshold", 25))),
                    List.of(rule("STOP_LOSS", Map.of(), null, 5.0))));

            assertEquals(1, result.rules().entry().size());
            assertTrue(result.rules().exit().isEmpty());
        }
    }

    @Nested
    @DisplayName("패턴 · 재무 · TA-Lib")
    class Kinds {

        @Test
        @DisplayName("차트 패턴 — 강세는 > 0, 약세는 < 0")
        void chartPatterns() {
            JsonNode bull = entryJson("DOUBLE_BOTTOM", Map.of("lookbackBars", 60));
            assertEquals("pattern", bull.get("left").get("kind").asText());
            assertEquals("double_bottom", bull.get("left").get("name").asText());
            assertEquals(">", bull.get("op").asText());
            assertEquals(0, bull.get("right").get("value").asInt());
            assertEquals(60, bull.get("left").get("args").get("lookbackBars").asInt());

            JsonNode bear = exitJson("DOUBLE_TOP", Map.of("lookbackBars", 60));
            assertEquals("double_top", bear.get("left").get("kind").asText().equals("pattern")
                    ? bear.get("left").get("name").asText() : "");
            assertEquals("<", bear.get("op").asText());
            assertEquals(0, bear.get("right").get("value").asInt());
        }

        @Test
        @DisplayName("캔들패턴은 kind=candle, 이름 그대로")
        void candlePatterns() {
            JsonNode c = entryJson(rule("TALIB:CDLDOJI", Map.of(), ">", 0.0), 0);

            assertEquals("candle", c.get("left").get("kind").asText());
            assertEquals("CDLDOJI", c.get("left").get("name").asText());
            assertEquals(">", c.get("op").asText());
            assertEquals(0, c.get("right").get("value").asInt());
            assertTrue(c.get("left").get("mult") == null, "캔들패턴에는 mult 를 쓸 수 없다");
        }

        @Test
        @DisplayName("TA-Lib 다중 출력은 이름에 점을 찍는다")
        void talibMultiOutput() {
            JsonNode c = entryJson(rule("TALIB:MACD.macdsignal",
                    Map.of("fastperiod", 12, "slowperiod", 26, "signalperiod", 9), ">", 0.0), 0);

            assertEquals("talib", c.get("left").get("kind").asText());
            assertEquals("MACD.macdsignal", c.get("left").get("name").asText());
            assertEquals(12, c.get("left").get("args").get("fastperiod").asInt());
        }

        @Test
        @DisplayName("PER/EPS 는 kind=fundamental, 인자 없음")
        void fundamentals() {
            JsonNode c = entryJson(rule("PER", Map.of(), "<", 15.0), 0);

            assertEquals("fundamental", c.get("left").get("kind").asText());
            assertEquals("per", c.get("left").get("name").asText());
            assertEquals("<", c.get("op").asText());
            assertEquals(15, c.get("right").get("value").asInt());
            assertTrue(c.get("left").get("args") == null, "파이썬 fundamental 은 인자를 받지 않는다");
        }
    }

    @Nested
    @DisplayName("여러 조건으로 펴지는 규칙")
    class MultiCondition {

        @Test
        @DisplayName("INSIDE_BAR_BREAKOUT 은 조건 3개(AND)")
        void insideBar() {
            var result = PythonRuleExporter.export(strategy(
                    List.of(rule("INSIDE_BAR_BREAKOUT", Map.of())), List.of()));
            JsonNode entry = MAPPER.valueToTree(result.rules()).get("entry");

            assertEquals(3, entry.size());
            assertEquals(1, entry.get(0).get("left").get("offset").asInt());
            assertEquals(2, entry.get(0).get("right").get("offset").asInt());
            assertEquals("<", entry.get(0).get("op").asText());
            assertEquals(">", entry.get(1).get("op").asText());
            assertEquals("close", entry.get(2).get("left").get("name").asText());
        }

        @Test
        @DisplayName("HIGHER_HIGH_BREAKOUT 은 조건 2개")
        void higherHigh() {
            var result = PythonRuleExporter.export(strategy(
                    List.of(rule("HIGHER_HIGH_BREAKOUT", Map.of("lookbackPeriod", 10))), List.of()));
            JsonNode entry = MAPPER.valueToTree(result.rules()).get("entry");

            assertEquals(2, entry.size());
            assertEquals("highest", entry.get(0).get("left").get("name").asText());
            assertEquals(10, entry.get(0).get("right").get("offset").asInt());
            assertEquals("close", entry.get(1).get("left").get("name").asText());
        }
    }

    @Nested
    @DisplayName("필터와 거부")
    class FiltersAndRefusal {

        @Test
        @DisplayName("필터는 진입 조건에 AND 로 합친다")
        void filtersFoldIntoEntry() {
            var result = PythonRuleExporter.export(strategy(
                    List.of(rule("ADX_TREND_STRENGTH", Map.of("period", 14, "threshold", 25))),
                    List.of(),
                    List.of(rule("VOLUME", Map.of("lookbackPeriod", 20, "minRatio", 1.5)))));

            assertEquals(2, result.rules().entry().size(), "진입 1 + 필터 1");
            assertTrue(result.notes().stream().anyMatch(n -> n.contains("필터")),
                    "합쳤다는 것을 알려 줘야 한다");
        }

        @Test
        @DisplayName("모르는 규칙이면 조용히 빼지 않고 거부한다")
        void refusesUnknownRule() {
            var e = assertThrows(PythonRuleExporter.CannotExport.class,
                    () -> PythonRuleExporter.export(strategy(
                            List.of(rule("SOME_FUTURE_JAVA_ONLY_RULE", Map.of())), List.of())));

            assertTrue(e.reasons().stream().anyMatch(s -> s.contains("SOME_FUTURE_JAVA_ONLY_RULE")),
                    "어떤 규칙이 문제인지 알려 줘야 한다: " + e.reasons());
        }

        @Test
        @DisplayName("OR 로 묶인 규칙은 거부한다 — 파이썬에 OR 이 없다")
        void refusesOr() {
            UserStrategyDefinition def = new UserStrategyDefinition(
                    "s1", "OR 전략", null,
                    List.of(rule("RSI", Map.of("period", 14)),
                            new RuleDefinition("ADX_TREND_STRENGTH", Map.of("period", 14),
                                    null, null, RuleCombineMode.OR)),
                    RuleCombineMode.AND,
                    List.of(), RuleCombineMode.AND, List.of(), RuleCombineMode.AND,
                    0, 0, 0, null, null, null, null, null, null, 0L, 0L);

            var e = assertThrows(PythonRuleExporter.CannotExport.class,
                    () -> PythonRuleExporter.export(def));
            assertTrue(e.reasons().stream().anyMatch(s -> s.contains("OR")), e.reasons().toString());
        }

        @Test
        @DisplayName("규칙 그룹이 2개 이상이면 거부한다 — 그룹 간은 OR")
        void refusesMultipleGroups() {
            UserStrategyDefinition def = new UserStrategyDefinition(
                    "s1", "그룹 전략", null,
                    List.of(), RuleCombineMode.AND, List.of(), RuleCombineMode.AND,
                    List.of(), RuleCombineMode.AND, 0, 0, 0, null, null, null, null,
                    List.of(new RuleGroup("g1", "A", true, List.of(rule("RSI", Map.of("period", 14)))),
                            new RuleGroup("g2", "B", true, List.of(rule("ADX_TREND_STRENGTH", Map.of())))),
                    null, 0L, 0L);

            var e = assertThrows(PythonRuleExporter.CannotExport.class,
                    () -> PythonRuleExporter.export(def));
            assertTrue(e.reasons().stream().anyMatch(s -> s.contains("그룹")), e.reasons().toString());
        }

        @Test
        @DisplayName("그룹이 하나면 그 안은 AND 라 옮길 수 있다")
        void singleGroupWorks() {
            UserStrategyDefinition def = new UserStrategyDefinition(
                    "s1", "그룹 전략", null,
                    List.of(), RuleCombineMode.AND, List.of(), RuleCombineMode.AND,
                    List.of(), RuleCombineMode.AND, 0, 0, 0, null, null, null, null,
                    List.of(new RuleGroup("g1", "A", true, List.of(
                            rule("MACD_CROSSES_ABOVE_ZERO", Map.of()),
                            rule("ADX_TREND_STRENGTH", Map.of("period", 14, "threshold", 25))))),
                    null, 0L, 0L);

            var result = PythonRuleExporter.export(def);
            assertEquals(2, result.rules().entry().size());
        }
    }

    @Nested
    @DisplayName("파이썬 파서가 거부할 값은 미리 막는다")
    class Validation {

        @Test
        @DisplayName("highest 기간이 2 미만이면 거부")
        void windowPeriodTooSmall() {
            var e = assertThrows(PythonRuleExporter.CannotExport.class,
                    () -> PythonRuleExporter.export(strategy(
                            List.of(rule("BREAKOUT", Map.of("lookbackPeriod", 1))), List.of())));
            assertTrue(e.reasons().stream().anyMatch(s -> s.contains("highest")), e.reasons().toString());
        }

        @Test
        @DisplayName("MACD fast 가 slow 이상이면 거부")
        void macdFastNotBelowSlow() {
            var e = assertThrows(PythonRuleExporter.CannotExport.class,
                    () -> PythonRuleExporter.export(strategy(
                            List.of(rule("MACD_CROSSES_ABOVE_SIGNAL",
                                    Map.of("fastPeriod", 26, "slowPeriod", 12))), List.of())));
            assertTrue(e.reasons().stream().anyMatch(s -> s.contains("MACD")), e.reasons().toString());
        }

        @Test
        @DisplayName("파이썬에 없는 연산자면 거부")
        void unknownOperator() {
            var e = assertThrows(PythonRuleExporter.CannotExport.class,
                    () -> PythonRuleExporter.export(strategy(
                            List.of(rule("TALIB:WILLR", Map.of("timeperiod", 14), "FLIP", -80.0)),
                            List.of())));
            assertTrue(e.reasons().stream().anyMatch(s -> s.contains("연산자")), e.reasons().toString());
        }
    }

    @Nested
    @DisplayName("생성된 JSON 이 파이썬 계약을 지킨다")
    class Contract {

        @Test
        @DisplayName("피연산자 kind 는 파이썬이 아는 8종뿐")
        void onlyKnownKinds() {
            List<String> known = List.of("indicator", "price", "const", "talib",
                    "window", "pattern", "candle", "fundamental");
            List<RuleDefinition> entries = List.of(
                    rule("RSI", Map.of("period", 14)),
                    rule("BREAKOUT", Map.of("lookbackPeriod", 20)),
                    rule("DOUBLE_BOTTOM", Map.of()),
                    rule("OBV_RISING", Map.of()),
                    rule("PRICE_CROSSES_ABOVE_SMA", Map.of("period", 20)),
                    rule("TALIB:CDLDOJI", Map.of(), ">", 0.0),
                    rule("PER", Map.of(), "<", 15.0));

            var result = PythonRuleExporter.export(strategy(entries, List.of()));
            JsonNode entry = MAPPER.valueToTree(result.rules()).get("entry");
            assertFalse(entry.isEmpty());
            for (JsonNode c : entry) {
                for (String side : List.of("left", "right")) {
                    String kind = c.get(side).get("kind").asText();
                    assertTrue(known.contains(kind), "모르는 kind: " + kind);
                }
                assertTrue(List.of("<", "<=", ">", ">=", "cross_above", "cross_below")
                        .contains(c.get("op").asText()), "모르는 op: " + c.get("op"));
            }
        }

        @Test
        @DisplayName("const 에는 kind 와 value 만 나간다")
        void constShape() {
            JsonNode right = entryJson("ADX_TREND_STRENGTH", Map.of("period", 14, "threshold", 25))
                    .get("right");
            assertEquals(2, right.size(), "const 에 name/args 가 붙으면 안 된다: " + right);
        }
    }
}
