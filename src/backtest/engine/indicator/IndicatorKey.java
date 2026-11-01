package backtest.engine.indicator;

import java.util.Arrays;
import java.util.Objects;

/**
 * 지표 캐시 키.
 * 종목/시리즈 ID + 지표 타입 + 기간/파라미터로 구성.
 */
public final class IndicatorKey {

    private final int seriesId;
    private final IndicatorType type;
    private final int[] params;

    public IndicatorKey(int seriesId, IndicatorType type, int... params) {
        this.seriesId = seriesId;
        this.type = Objects.requireNonNull(type);
        this.params = params != null ? params.clone() : new int[0];
    }

    public static IndicatorKey sma(int seriesId, int period) {
        return new IndicatorKey(seriesId, IndicatorType.SMA, period);
    }

    public static IndicatorKey ema(int seriesId, int period) {
        return new IndicatorKey(seriesId, IndicatorType.EMA, period);
    }

    public static IndicatorKey rsi(int seriesId, int period) {
        return new IndicatorKey(seriesId, IndicatorType.RSI, period);
    }

    public static IndicatorKey atr(int seriesId, int period) {
        return new IndicatorKey(seriesId, IndicatorType.ATR, period);
    }

    public static IndicatorKey macd(int seriesId, int fast, int slow, int signal) {
        return new IndicatorKey(seriesId, IndicatorType.MACD, fast, slow, signal);
    }

    public static IndicatorKey bb(int seriesId, int period) {
        return bb(seriesId, period, 200); // stdDev 2.0 default
    }

    public static IndicatorKey bb(int seriesId, int period, int stdDevMultiplier100) {
        return new IndicatorKey(seriesId, IndicatorType.BB, period, stdDevMultiplier100);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        IndicatorKey that = (IndicatorKey) o;
        return seriesId == that.seriesId && type == that.type && Arrays.equals(params, that.params);
    }

    @Override
    public int hashCode() {
        int result = Objects.hash(seriesId, type);
        result = 31 * result + Arrays.hashCode(params);
        return result;
    }

    public static IndicatorKey stoch(int seriesId, int kPeriod, int dPeriod) {
        return new IndicatorKey(seriesId, IndicatorType.STOCH, kPeriod, dPeriod);
    }

    public static IndicatorKey roc(int seriesId, int period) {
        return new IndicatorKey(seriesId, IndicatorType.ROC, period);
    }

    public static IndicatorKey cci(int seriesId, int period) {
        return new IndicatorKey(seriesId, IndicatorType.CCI, period);
    }

    public static IndicatorKey obv(int seriesId) {
        return new IndicatorKey(seriesId, IndicatorType.OBV);
    }

    public static IndicatorKey adx(int seriesId, int period) {
        return new IndicatorKey(seriesId, IndicatorType.ADX, period);
    }

    public enum IndicatorType {
        SMA, EMA, RSI, ATR, MACD, BB, STOCH, ROC, CCI, OBV, ADX
    }
}
