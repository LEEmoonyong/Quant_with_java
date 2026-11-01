package backtest.execution;

import backtest.engine.data.Timeframe;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 자바 타임프레임 → 파이썬 집행기 타임프레임.
 *
 * <h2>★ 자바가 더 많다. 없는 것은 조용히 바꾸지 않고 거부한다</h2>
 *
 * <p>자바는 12종(M10·M30·H4·MN1·Y1 포함), 파이썬은 7종이다. 30분봉으로 검증한
 * 전략을 15분봉이나 1시간봉으로 "가장 가깝게" 바꿔 넣으면, <b>검증한 것과 다른
 * 것을 실행하게 된다.</b> 그 순간 게이트 5(검증 기록)가 지키던 것이 사라진다.
 *
 * <p>그래서 매핑에 없으면 예외를 던진다. 사용자는 파이썬이 아는 주기로 다시
 * 백테스트하면 된다 — 몇 분 걸리는 일이고, 대안은 근거 없는 자동매매다.
 */
public final class TimeframeBridge {

    /** 자바 → 파이썬. 파이썬 {@code qus.core.models.Timeframe} 의 값과 글자까지 같아야 한다. */
    private static final Map<Timeframe, String> TO_PYTHON = new LinkedHashMap<>();

    static {
        TO_PYTHON.put(Timeframe.M1, "1m");
        TO_PYTHON.put(Timeframe.M3, "3m");
        TO_PYTHON.put(Timeframe.M5, "5m");
        TO_PYTHON.put(Timeframe.M15, "15m");
        TO_PYTHON.put(Timeframe.H1, "1h");
        TO_PYTHON.put(Timeframe.D1, "1d");
        TO_PYTHON.put(Timeframe.W1, "1w");
        // M10 · M30 · H4 · MN1 · Y1 은 파이썬에 없다. 일부러 비워 둔 것이다.
    }

    private TimeframeBridge() {
    }

    /**
     * @throws IllegalArgumentException 파이썬이 모르는 주기일 때. 문구가 곧 사용자 안내다.
     */
    public static String toPython(String interval) {
        Timeframe tf = Timeframe.from(interval);
        if (tf == null) {
            throw new IllegalArgumentException("알 수 없는 타임프레임이다: " + interval);
        }
        String py = TO_PYTHON.get(tf);
        if (py == null) {
            throw new IllegalArgumentException(
                    "집행기가 다루지 않는 타임프레임이다: " + interval + " (" + tf.name() + "). "
                            + "집행기가 아는 것은 " + String.join(", ", TO_PYTHON.values()) + " 뿐이다. "
                            + "가장 가까운 주기로 바꿔 보내면 검증한 것과 다른 것을 실행하게 되므로 "
                            + "그렇게 하지 않는다 — 그 주기로 다시 백테스트할 것.");
        }
        return py;
    }

    /** 화면이 "보낼 수 있는 주기"만 고르게 하려고 목록을 준다. */
    public static Map<Timeframe, String> supported() {
        return Map.copyOf(TO_PYTHON);
    }
}
