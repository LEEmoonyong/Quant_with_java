package backtest.execution;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 집행기 호출기 — <b>보내지 않는 것</b>을 검증한다.
 *
 * <p>여기서 확인하려는 것은 "무엇을 부를 수 있나"가 아니라 "무엇을 부를 수 <b>없나</b>"다.
 * 자동매매를 시작하는 버튼이 자바 화면에 생기는 순간 승인 창구가 둘이 된다.
 */
class PythonExecutorClientTest {

    private static PythonExecutorClient client() {
        ExecutorProperties props = new ExecutorProperties();
        // 절대 닿지 않는 포트. 허용 목록 검사가 **네트워크 이전에** 일어나는지 보려는 것이다.
        props.setUrl("http://127.0.0.1:1");
        return new PythonExecutorClient(props);
    }

    @Test
    @DisplayName("★ 허용 목록 밖의 경로는 네트워크를 타기 전에 거부된다")
    void 목록_밖은_연결하지_않는다() {
        // 닿지 않는 주소인데도 Unavailable 이 아니라 IllegalArgumentException 이 나야
        // "네트워크 이전에 막혔다"는 뜻이다.
        for (String forbidden : new String[]{
                "/api/anything", "/api/kill", "/", "/api/order/cancel-all"}) {
            Exception e = assertThrows(IllegalArgumentException.class,
                    () -> client().post(forbidden, java.util.Map.of()), forbidden);
            assertTrue(e.getMessage().contains("WRITE_ALLOWED"), e.getMessage());
        }
    }

    @Test
    @DisplayName("★ 조회도 허용 목록이 있다 — 열린 프록시가 아니다")
    void 조회도_목록이_있다() {
        Exception e = assertThrows(IllegalArgumentException.class,
                () -> client().get("/api/secret"));
        assertTrue(e.getMessage().contains("READ_ALLOWED"), e.getMessage());
    }

    @Test
    @DisplayName("집행 콘솔이 쓰는 경로는 전부 허용 목록에 있다")
    void 콘솔_경로가_열려_있다() {
        // 화면이 부르는데 목록에 없으면 런타임에야 발견된다. 여기서 고정한다.
        for (String write : new String[]{
                "/api/order/preview", "/api/order/submit",
                "/api/groups/save", "/api/groups/check", "/api/groups/start", "/api/groups/stop",
                "/api/presets/create", "/api/presets/import-backtest",
                "/api/symbols/add", "/api/data/sync"}) {
            assertTrue(PythonExecutorClient.WRITE_ALLOWED.contains(write), write);
        }
        for (String read : new String[]{
                "/api/health", "/api/overview", "/api/session", "/api/account", "/api/portfolio",
                "/api/orders", "/api/fills", "/api/groups", "/api/presets", "/api/data",
                "/api/exchanges", "/api/symbols/search"}) {
            assertTrue(PythonExecutorClient.READ_ALLOWED.contains(read), read);
        }
    }

    @Test
    @DisplayName("쿼리스트링이 붙어도 허용 목록이 통한다")
    void 쿼리스트링을_떼고_본다() {
        // `/api/fills?symbol=AAPL` 이 막히면 체결 조회가 통째로 죽는다.
        ExecutorException.Unavailable e = assertThrows(ExecutorException.Unavailable.class,
                () -> client().get("/api/fills?symbol=AAPL"));
        // 허용 목록을 통과해 실제 연결까지 갔다는 뜻이다 (주소가 닿지 않아 Unavailable).
        assertTrue(e.getMessage().contains("닿지 못했다"), e.getMessage());
    }

    @Test
    @DisplayName("★ 게이트를 넓힌 것이 아니라 목록을 넓혔다 — 파이썬 쪽 검사는 그대로다")
    void 목록과_게이트는_다르다() {
        // 자바는 '보낼 수 있다'까지만 정한다. 주문이 실제로 나가는지는 집행기가 정한다
        // (trading.py 게이트 / groups.check_runnable 게이트 8개).
        assertFalse(PythonExecutorClient.WRITE_ALLOWED.contains("/api/gates/disable"),
                "게이트를 끄는 경로 같은 것은 애초에 저쪽에도 없어야 한다");
    }

    @Test
    @DisplayName("집행기에 닿지 못하면 켜라고 알려준다")
    void 닿지_못하면_안내한다() {
        ExecutorException.Unavailable e = assertThrows(ExecutorException.Unavailable.class,
                () -> client().get("/api/health"));
        assertTrue(e.getMessage().contains("qus.cli web"),
                "무엇을 켜야 하는지가 문구에 있어야 한다: " + e.getMessage());
    }

    @Test
    @DisplayName("연동이 꺼져 있으면 호출 자체를 하지 않는다")
    void 꺼져_있으면_부르지_않는다() {
        ExecutorProperties props = new ExecutorProperties();
        props.setEnabled(false);
        PythonExecutorClient off = new PythonExecutorClient(props);

        assertFalse(off.isEnabled());
        ExecutorException.Unavailable e = assertThrows(ExecutorException.Unavailable.class,
                () -> off.get("/api/health"));
        assertTrue(e.getMessage().contains("enabled=false"), e.getMessage());
    }

    @Test
    @DisplayName("끝 슬래시가 있어도 경로가 겹치지 않는다")
    void 끝_슬래시를_정리한다() {
        ExecutorProperties props = new ExecutorProperties();
        props.setUrl("http://127.0.0.1:8765///");
        assertEquals("http://127.0.0.1:8765", props.baseUrl());
    }
}
