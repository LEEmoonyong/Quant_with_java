package backtest.engine.data;

import java.time.LocalDateTime;

/**
 * 데이터 결측 구간.
 */
public record MissingDataGap(
        int startBarIndex,
        int endBarIndex,
        LocalDateTime startTime,
        LocalDateTime endTime,
        GapHandling handling
) {
    public enum GapHandling {
        /** 결측 구간의 바 건너뛰기 */
        SKIP_BARS,
        /** 직전 종가로 채우기 (OHLC = prevClose, volume = 0) */
        FILL_PREVIOUS_CLOSE,
        /** 선형 보간 (OHLCV) */
        INTERPOLATE
    }

    public static MissingDataGap of(int startBarIndex, int endBarIndex, GapHandling handling) {
        return new MissingDataGap(startBarIndex, endBarIndex, null, null, handling);
    }

    public static MissingDataGap of(LocalDateTime startTime, LocalDateTime endTime, GapHandling handling) {
        return new MissingDataGap(-1, -1, startTime, endTime, handling);
    }
}
