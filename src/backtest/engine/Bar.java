package backtest.engine;

import java.time.LocalDateTime;

/**
 * OHLCV 시계열 데이터의 단일 봉(Bar)을 나타내는 불변 클래스.
 * 백테스트 엔진의 기본 데이터 단위.
 */
public record Bar(
        LocalDateTime timestamp,
        double open,
        double high,
        double low,
        double close,
        long volume
) {
    public Bar {
        if (open < 0 || high < 0 || low < 0 || close < 0 || volume < 0) {
            throw new IllegalArgumentException("OHLCV 값은 0 이상이어야 합니다.");
        }
    }
}
