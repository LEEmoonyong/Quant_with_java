package backtest.execution;

import backtest.api.dto.BacktestResponseDto;
import backtest.api.dto.SingleMarketBacktestRequestDto;
import backtest.api.service.BacktestApiService;
import backtest.api.service.UserStrategyService;
import backtest.builder.RuleCombineMode;
import backtest.builder.RuleDefinition;
import backtest.builder.UserStrategyDefinition;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * B1 전송 검증.
 *
 * <p>가장 중요한 것은 <b>단위와 부호</b>다. 자바의 최대낙폭은 양수 크기이고 파이썬은
 * 음수를 기대하는데, 그대로 보내면 -8.5% 낙폭이 +8.5% 로 저장되며 <b>아무도 경고하지
 * 않는다</b>. 이런 종류의 실수는 몇 달 뒤 계좌에서 발견된다.
 */
class ExecutionPushServiceTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    // ---------------------------------------------------------------- 도구

    private static UserStrategyDefinition strategy() {
        // 되돌림을 끄면 rsi <= 30 한 줄로 깔끔하게 내보내진다 (PythonRuleExporterTest 참고).
        RuleDefinition entry = new RuleDefinition(
                "RSI", Map.of("period", 14, "oversold", 30, "requireRebound", false), null, null, null);
        return new UserStrategyDefinition(
                "s1", "테스트 전략", null,
                List.of(entry), RuleCombineMode.AND,
                List.of(), RuleCombineMode.AND,
                List.of(), RuleCombineMode.AND,
                0, 0, 0,
                null, null, null, null, null, null, 0L, 0L);
    }

    /** 성적만 정하면 되는 응답 만들기. 나머지 필드는 이 검증과 무관하다. */
    private static BacktestResponseDto result(double totalReturnPct, double winRatePct,
                                              double maxDrawdownPct, double sharpe,
                                              int trades, int bars) {
        var ctx = new BacktestResponseDto.MarketContextDto(
                "AAPL", "D1", "2024-01-01", "2024-12-31", bars, "yahoo");
        return new BacktestResponseDto(
                "테스트 전략", totalReturnPct, winRatePct, maxDrawdownPct, sharpe, trades,
                List.of(100.0, 101.0), null, null, null, null, null, null, null,
                ctx, null, null, null, null, null, null, null, null, null, null);
    }

    private record Rig(ExecutionPushService service, PythonExecutorClient executor,
                       BacktestApiService backtest) {}

    private static Rig rig(BacktestResponseDto response) {
        UserStrategyService strategies = mock(UserStrategyService.class);
        when(strategies.getById("s1")).thenReturn(Optional.of(strategy()));

        BacktestApiService backtest = mock(BacktestApiService.class);
        when(backtest.runSingleMarketBacktest(any())).thenReturn(response);

        PythonExecutorClient executor = mock(PythonExecutorClient.class);
        when(executor.post(eq("/api/presets/import-backtest"), any()))
                .thenReturn(MAPPER.createObjectNode().put("validated", true).put("rules_matched", true));

        return new Rig(new ExecutionPushService(strategies, backtest, executor), executor, backtest);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> capturePayload(PythonExecutorClient executor) {
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(executor).post(eq("/api/presets/import-backtest"), captor.capture());
        return (Map<String, Object>) captor.getValue();
    }

    /** 기본 요청. 전략 이름이 한글이라 프리셋 이름을 직접 준다 (아래 이름 테스트 참고). */
    private static ExecutionPushService.PushRequest request() {
        return new ExecutionPushService.PushRequest(
                "s1", "aapl", "D1", "2024-01-01", "2024-12-31", "test-preset", null);
    }

    /** 이름을 주지 않은 요청 — 전략 이름에서 만들어야 하는 경우. */
    private static ExecutionPushService.PushRequest requestWithoutPresetName() {
        return new ExecutionPushService.PushRequest(
                "s1", "aapl", "D1", "2024-01-01", "2024-12-31", null, null);
    }

    // ---------------------------------------------------------------- 검증

    @Test
    @DisplayName("★ 최대낙폭은 부호를 뒤집어 보낸다 — 자바는 양수 크기, 파이썬은 음수")
    void 낙폭_부호를_뒤집는다() {
        Rig r = rig(result(35.0, 55.0, 8.5, 1.2, 12, 250));
        r.service().push(request());

        Map<String, Object> payload = capturePayload(r.executor());
        assertEquals(-8.5, ((Number) payload.get("max_drawdown_pct")).doubleValue(), 1e-9,
                "그대로 보내면 -8.5% 낙폭이 +8.5% 로 저장되고 아무도 경고하지 않는다");
    }

    @Test
    @DisplayName("수익률·승률은 이미 퍼센트라 그대로 보낸다")
    void 퍼센트는_그대로_보낸다() {
        Rig r = rig(result(35.0, 55.0, 8.5, 1.2, 12, 250));
        r.service().push(request());

        Map<String, Object> payload = capturePayload(r.executor());
        assertEquals(35.0, ((Number) payload.get("total_return_pct")).doubleValue(), 1e-9);
        assertEquals(55.0, ((Number) payload.get("win_rate_pct")).doubleValue(), 1e-9);
        assertEquals(1.2, ((Number) payload.get("sharpe")).doubleValue(), 1e-9);
    }

    @Test
    @DisplayName("샤프가 NaN/무한이면 아예 빼고 보낸다 (파이썬이 숫자 아닌 값을 거부한다)")
    void 샤프가_숫자가_아니면_뺀다() {
        for (double bad : new double[]{Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
            Rig r = rig(result(10.0, 50.0, 5.0, bad, 3, 100));
            r.service().push(request());
            assertFalse(capturePayload(r.executor()).containsKey("sharpe"), "sharpe=" + bad);
        }
    }

    @Test
    @DisplayName("★ 체결이 없으면 보내지 않는다 — 아무것도 증명하지 않은 결과다")
    void 무체결은_보내지_않는다() {
        Rig r = rig(result(0.0, 0.0, 0.0, 0.0, 0, 250));

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> r.service().push(request()));
        assertTrue(e.getMessage().contains("0체결"), e.getMessage());
        verify(r.executor(), never()).post(any(), any());
    }

    @Test
    @DisplayName("★ 파이썬이 모르는 주기는 백테스트를 돌리기 전에 막는다")
    void 지원하지_않는_주기는_백테스트도_안_돌린다() {
        Rig r = rig(result(10.0, 50.0, 5.0, 1.0, 3, 100));
        var req = new ExecutionPushService.PushRequest(
                "s1", "AAPL", "M30", "2024-01-01", "2024-12-31", null, null);

        assertThrows(IllegalArgumentException.class, () -> r.service().push(req));
        verify(r.backtest(), never()).runSingleMarketBacktest(any(SingleMarketBacktestRequestDto.class));
        verify(r.executor(), never()).post(any(), any());
    }

    @Test
    @DisplayName("종목은 대문자로, 봉 수와 체결 수는 백테스트가 준 값 그대로")
    void 종목과_봉수를_정리해_보낸다() {
        Rig r = rig(result(35.0, 55.0, 8.5, 1.2, 12, 250));
        r.service().push(request());  // symbol 을 소문자 "aapl" 로 줬다

        Map<String, Object> payload = capturePayload(r.executor());
        assertEquals("AAPL", payload.get("symbol"));
        assertEquals(250, ((Number) payload.get("bars")).intValue());
        assertEquals(12, ((Number) payload.get("fills")).intValue());
        assertEquals("1d", payload.get("timeframe"));
    }

    @Test
    @DisplayName("★ 한글 전략 이름으로는 프리셋 이름을 만들 수 없다 — 집행기가 파일명으로 쓴다")
    void 한글_이름은_직접_정해야_한다() {
        // 실측: 처음엔 한글을 남겼고 집행기가 거부했다(qus.presets.validate_name 은
        // [a-z0-9][a-z0-9_-]{0,63} 만 받는다). 자바 테스트만으로는 안 잡혔던 자리다.
        Rig r = rig(result(35.0, 55.0, 8.5, 1.2, 12, 250));

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> r.service().push(requestWithoutPresetName()));  // 전략 이름이 "테스트 전략"
        assertTrue(e.getMessage().contains("프리셋 이름을 직접 정할 것"), e.getMessage());
        verify(r.executor(), never()).post(any(), any());
    }

    @Test
    @DisplayName("이름을 직접 주면 집행기가 받는 모양으로 다듬는다")
    void 프리셋_이름을_다듬는다() {
        Rig r = rig(result(35.0, 55.0, 8.5, 1.2, 12, 250));
        var req = new ExecutionPushService.PushRequest(
                "s1", "AAPL", "D1", "2024-01-01", "2024-12-31", "  RSI Oversold (테스트) ", null);

        var out = r.service().push(req);

        assertEquals("rsi-oversold", out.preset(), "한글·공백·괄호는 하이픈으로, 끝의 하이픈은 뗀다");
        assertEquals("rsi-oversold", capturePayload(r.executor()).get("preset"));
    }

    @Test
    @DisplayName("한글 이름은 label 로 그대로 넘어간다 — 화면에서는 보인다")
    void 한글_이름은_label_로_간다() {
        Rig r = rig(result(35.0, 55.0, 8.5, 1.2, 12, 250));
        var req = new ExecutionPushService.PushRequest(
                "s1", "AAPL", "D1", "2024-01-01", "2024-12-31", "my-preset", null);

        r.service().push(req);

        assertEquals("테스트 전략", capturePayload(r.executor()).get("label"));
    }

    @Test
    @DisplayName("규칙 JSON 이 함께 실린다 — 이것이 있어야 저쪽이 대조한다")
    void 규칙을_함께_보낸다() {
        Rig r = rig(result(35.0, 55.0, 8.5, 1.2, 12, 250));
        r.service().push(request());

        Object rules = capturePayload(r.executor()).get("rules");
        var json = MAPPER.valueToTree(rules);
        assertEquals(1, json.get("entry").size());
        assertEquals("rsi", json.get("entry").get(0).get("left").get("name").asText());
    }

    @Test
    @DisplayName("없는 전략은 백테스트도 돌리지 않고 거부한다")
    void 없는_전략은_거부한다() {
        UserStrategyService strategies = mock(UserStrategyService.class);
        when(strategies.getById(any())).thenReturn(Optional.empty());
        BacktestApiService backtest = mock(BacktestApiService.class);
        PythonExecutorClient executor = mock(PythonExecutorClient.class);
        var service = new ExecutionPushService(strategies, backtest, executor);

        assertThrows(IllegalArgumentException.class, () -> service.push(request()));
        verify(backtest, never()).runSingleMarketBacktest(any());
    }

    @Test
    @DisplayName("보호 청산은 결과에 따로 실려 온다 — 아직 사람이 옮겨야 하는 것이다")
    void 보호_청산을_돌려준다() {
        Rig r = rig(result(35.0, 55.0, 8.5, 1.2, 12, 250));
        var out = r.service().push(request());

        // 이 전략에는 손절이 없으므로 목록이 비어 있다. 중요한 것은 **필드가 있다**는 것 —
        // 화면이 이걸 보고 "티커 설정에 옮겨 적으라"고 말한다.
        assertTrue(out.protectiveExits().isEmpty());
        assertEquals(-8.5, out.metrics().maxDrawdownPct(), 1e-9);
    }
}
