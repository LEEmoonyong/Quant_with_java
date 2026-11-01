package backtest.execution;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 타임프레임 다리 검증.
 *
 * <p>이 클래스의 가치는 변환이 아니라 <b>거부</b>에 있다. 자바에만 있는 주기를
 * "가장 가까운 것"으로 바꿔 보내면 검증한 것과 다른 것을 실행하게 된다.
 */
class TimeframeBridgeTest {

    @Test
    @DisplayName("파이썬이 아는 7종은 그대로 변환된다")
    void 일곱_종은_변환된다() {
        assertEquals("1m", TimeframeBridge.toPython("M1"));
        assertEquals("3m", TimeframeBridge.toPython("M3"));
        assertEquals("5m", TimeframeBridge.toPython("M5"));
        assertEquals("15m", TimeframeBridge.toPython("M15"));
        assertEquals("1h", TimeframeBridge.toPython("H1"));
        assertEquals("1d", TimeframeBridge.toPython("D1"));
        assertEquals("1w", TimeframeBridge.toPython("W1"));
    }

    @Test
    @DisplayName("★ 자바에만 있는 주기는 가장 가까운 것으로 바꾸지 않고 거부한다")
    void 파이썬에_없는_주기는_거부한다() {
        for (String only : new String[]{"M10", "M30", "H4", "MN1", "Y1"}) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> TimeframeBridge.toPython(only), only + " 은 집행기에 없다");
            assertTrue(e.getMessage().contains("집행기가 다루지 않는"),
                    "왜 거부하는지가 문구에 있어야 한다: " + e.getMessage());
        }
    }

    @Test
    @DisplayName("알 수 없는 문자열도 거부한다")
    void 알_수_없는_주기는_거부한다() {
        assertThrows(IllegalArgumentException.class, () -> TimeframeBridge.toPython("99x"));
        assertThrows(IllegalArgumentException.class, () -> TimeframeBridge.toPython(""));
    }

    @Test
    @DisplayName("지원 목록은 파이썬 Timeframe 값과 글자까지 같다")
    void 지원_목록이_파이썬_값과_같다() {
        assertTrue(TimeframeBridge.supported().values().containsAll(
                java.util.List.of("1m", "3m", "5m", "15m", "1h", "1d", "1w")));
        assertEquals(7, TimeframeBridge.supported().size());
    }
}
