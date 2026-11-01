package backtest.engine.talib;

import backtest.api.service.RuleEngine;
import backtest.builder.RuleCombineMode;
import backtest.builder.RuleDefinition;
import backtest.engine.Bar;
import backtest.engine.Position;
import backtest.engine.Signal;
import backtest.engine.StrategyContext;
import backtest.engine.rule.EntryRule;
import backtest.engine.rule.ExitRule;
import backtest.engine.rule.Filter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 전략 규칙에서 {@code TALIB:} 지표를 고를 수 있는지 검증한다.
 *
 * <p>값 자체가 TA-Lib 과 같은지는 {@link TaLibParityTest} 가 본다. 여기서는
 * "규칙 JSON → 실제 규칙 객체 → 지표 값" 배선이 이어지는지만 확인한다.
 */
class TaSeriesTest {

    private static List<Bar> bars(int n) {
        List<Bar> out = new ArrayList<>(n);
        LocalDateTime t = LocalDateTime.of(2024, 1, 1, 9, 0);
        double price = 100.0;
        for (int i = 0; i < n; i++) {
            // 오르내림이 섞여야 WILLR·RSI 같은 지표가 양끝에 붙지 않는다.
            price += Math.sin(i / 5.0) * 1.5 + Math.cos(i / 13.0);
            double open = price - 0.3;
            double close = price + 0.3;
            double high = price + 1.0;
            double low = price - 1.0;
            out.add(new Bar(t.plusDays(i), open, high, low, close, 1_000_000L + i));
        }
        return out;
    }

    private static StrategyContext ctx(List<Bar> bars, int index) {
        return new StrategyContext(bars, index, (Position) null, 10_000, 10_000);
    }

    @Test
    @DisplayName("TALIB: 지표 값이 Ta 를 직접 부른 값과 같다")
    void seriesMatchesDirectCall() {
        List<Bar> bars = bars(120);
        double[] expected = Ta.WILLR(Ta.high(bars), Ta.low(bars), Ta.close(bars), 14);

        for (int i : new int[]{0, 12, 13, 14, 60, 119}) {
            double actual = TaSeries.valueAt(bars, "TALIB:WILLR", Map.of("timeperiod", 14), i);
            if (Double.isNaN(expected[i])) {
                assertTrue(Double.isNaN(actual), "i=" + i + " 는 워밍업 구간이라 NaN 이어야 한다");
            } else {
                assertEquals(expected[i], actual, 1e-12, "i=" + i);
            }
        }
    }

    @Test
    @DisplayName("파라미터를 생략하면 TA-Lib 기본값을 쓴다")
    void defaultParamsMatchTaLib() {
        List<Bar> bars = bars(120);
        double withDefault = TaSeries.valueAt(bars, "TALIB:WILLR", Map.of(), 100);
        double explicit = TaSeries.valueAt(bars, "TALIB:WILLR", Map.of("timeperiod", 14), 100);
        assertEquals(explicit, withDefault, 1e-12);
    }

    @Test
    @DisplayName("출력이 여러 개인 함수는 .출력이름 으로 고른다")
    void selectsNamedOutput() {
        List<Bar> bars = bars(200);
        var macd = Ta.MACD(Ta.close(bars), 12, 26, 9);
        Map<String, Object> p = Map.of("fastperiod", 12, "slowperiod", 26, "signalperiod", 9);

        assertEquals(macd.macd()[150], TaSeries.valueAt(bars, "TALIB:MACD.macd", p, 150), 1e-12);
        assertEquals(macd.macdsignal()[150], TaSeries.valueAt(bars, "TALIB:MACD.macdsignal", p, 150), 1e-12);
        assertEquals(macd.macdhist()[150], TaSeries.valueAt(bars, "TALIB:MACD.macdhist", p, 150), 1e-12);
        // 출력명을 생략하면 첫 번째 출력
        assertEquals(macd.macd()[150], TaSeries.valueAt(bars, "TALIB:MACD", p, 150), 1e-12);
    }

    @Test
    @DisplayName("없는 출력 이름은 가능한 값을 알려주며 거부한다")
    void rejectsUnknownOutput() {
        List<Bar> bars = bars(120);
        var e = assertThrows(IllegalArgumentException.class,
                () -> TaSeries.valueAt(bars, "TALIB:MACD.nope", Map.of(), 100));
        assertTrue(e.getMessage().contains("macdsignal"), "가능한 출력 목록을 알려줘야 한다: " + e.getMessage());
    }

    @Test
    @DisplayName("캔들패턴은 0 / +100 / -100 만 낸다")
    void patternsProduceTaLibCodes() {
        List<Bar> bars = bars(300);
        for (int i = 0; i < bars.size(); i++) {
            double v = TaSeries.valueAt(bars, "TALIB:CDLENGULFING", Map.of(), i);
            assertTrue(v == 0 || v == 100 || v == -100, "i=" + i + " 값=" + v);
        }
    }

    @Test
    @DisplayName("RuleEngine 이 TALIB: 규칙을 진입/청산/필터로 만든다")
    void ruleEngineBuildsTaLibRules() {
        List<Bar> bars = bars(200);

        EntryRule entry = RuleEngine.buildEntryRule(List.of(
                new RuleDefinition("TALIB:WILLR", Map.of("timeperiod", 14), "<", -80.0)),
                RuleCombineMode.AND);
        assertNotNull(entry, "TALIB: 진입 규칙이 만들어져야 한다");

        ExitRule exit = RuleEngine.buildExitRule(List.of(
                new RuleDefinition("TALIB:WILLR", Map.of("timeperiod", 14), ">", -20.0)),
                RuleCombineMode.AND);
        assertNotNull(exit, "TALIB: 청산 규칙이 만들어져야 한다");

        Filter filter = RuleEngine.buildFilter(List.of(
                new RuleDefinition("TALIB:ADX", Map.of("timeperiod", 14), ">", 20.0)),
                RuleCombineMode.AND);
        assertNotNull(filter, "TALIB: 필터가 만들어져야 한다");

        // 규칙이 실제로 지표를 읽고 신호를 낸다 (전 구간에서 HOLD 만 나오면 배선이 끊긴 것)
        double[] willr = Ta.WILLR(Ta.high(bars), Ta.low(bars), Ta.close(bars), 14);
        boolean anyBuy = false;
        for (int i = 1; i < bars.size(); i++) {
            if (entry.evaluate(ctx(bars, i)) == Signal.BUY) {
                assertTrue(willr[i] < -80.0, "i=" + i + " 에서 WILLR=" + willr[i] + " 인데 매수가 났다");
                anyBuy = true;
            }
        }
        assertTrue(anyBuy, "이 데이터에서는 WILLR < -80 구간이 있어야 한다");
    }

    @Test
    @DisplayName("필터는 워밍업 구간에서 진입을 막는다")
    void filterBlocksDuringWarmup() {
        List<Bar> bars = bars(200);
        Filter filter = RuleEngine.buildFilter(List.of(
                new RuleDefinition("TALIB:ADX", Map.of("timeperiod", 14), ">", 0.0)),
                RuleCombineMode.AND);
        // ADX(14) 의 lookback 은 27 이라 그 앞은 값이 없다.
        assertEquals(27, Ta.lookback("ADX", 14));
        assertFalse(filter.allow(ctx(bars, 26)), "워밍업 구간에서는 통과시키면 안 된다");
        assertTrue(filter.allow(ctx(bars, 100)), "값이 생긴 뒤에는 통과해야 한다");
    }

    @Test
    @DisplayName("레지스트리에 파이썬이 노출하는 160개가 그대로 있다")
    void registryCoversEveryFunction() {
        assertEquals(160, TaRegistry.all().size());
        assertTrue(TaRegistry.contains("WILLR"));
        assertTrue(TaRegistry.contains("CDLENGULFING"));
        // MAVP 는 파이썬 쪽에서 노출하지 않으므로 여기서도 고를 수 없어야 한다.
        assertFalse(TaRegistry.contains("MAVP"));

        var spec = TaRegistry.find("WILLR");
        assertEquals(List.of("high", "low", "close"), spec.inputs());
        assertEquals("timeperiod", spec.params().get(0).name());
        assertEquals(14.0, spec.params().get(0).defaultValue());
    }
}
