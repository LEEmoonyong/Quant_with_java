package backtest.engine.indicator;

import backtest.engine.Bar;
import backtest.engine.Indicators;

import java.util.List;

/**
 * 지표 계산 서비스. IndicatorCache를 사용해 중복 계산을 제거한다.
 * 전략 간 공통 지표 재사용, 멀티스레드 안전.
 */
public final class IndicatorService {

    private final IndicatorCache cache;

    public IndicatorService() {
        this(new IndicatorCache());
    }

    public IndicatorService(IndicatorCache cache) {
        this.cache = cache;
    }

    /**
     * 시리즈 ID (bars identity 기반). 동일 bars 참조 = 동일 ID.
     */
    public static int seriesId(List<Bar> bars) {
        return System.identityHashCode(bars);
    }

    /** SMA at index i (rolling period) */
    public double smaAt(List<Bar> bars, int period, int index) {
        int sid = seriesId(bars);
        double[] arr = cache.getOrComputeSeries(IndicatorKey.sma(sid, period), () -> Indicators.smaSeries(bars, period));
        if (index < 0 || index >= arr.length) return 0;
        return arr[index];
    }

    /** EMA at index i */
    public double emaAt(List<Bar> bars, int period, int index) {
        int sid = seriesId(bars);
        double[] arr = cache.getOrComputeSeries(IndicatorKey.ema(sid, period), () -> Indicators.emaSeries(bars, period));
        if (index < 0 || index >= arr.length) return 0;
        return arr[index];
    }

    /** RSI at index i */
    public double rsiAt(List<Bar> bars, int period, int index) {
        int sid = seriesId(bars);
        double[] arr = cache.getOrComputeSeries(IndicatorKey.rsi(sid, period), () -> Indicators.rsiSeries(bars, period));
        if (index < 0 || index >= arr.length) return 50;
        return arr[index];
    }

    /** ATR at index i */
    public double atrAt(List<Bar> bars, int period, int index) {
        int sid = seriesId(bars);
        double[] arr = cache.getOrComputeSeries(IndicatorKey.atr(sid, period), () -> Indicators.atrSeries(bars, period));
        if (index < 0 || index >= arr.length) return 0;
        return arr[index];
    }

    /** MACD at index i. fast=12, slow=26, signal=9 */
    public Indicators.MacdResult macd(List<Bar> bars, int fastPeriod, int slowPeriod, int signalPeriod) {
        int sid = seriesId(bars);
        return cache.getOrCompute(
                IndicatorKey.macd(sid, fastPeriod, slowPeriod, signalPeriod),
                () -> Indicators.macdSeries(bars, fastPeriod, slowPeriod, signalPeriod)
        );
    }

    /** Bollinger Bands. period=20, stdDevMultiplier=2.0 기본 */
    public Indicators.BbResult bollingerBands(List<Bar> bars, int period) {
        return bollingerBands(bars, period, 2.0);
    }

    public Indicators.BbResult bollingerBands(List<Bar> bars, int period, double stdDevMultiplier) {
        int sid = seriesId(bars);
        int std100 = (int) Math.round(stdDevMultiplier * 100);
        return cache.getOrCompute(
                IndicatorKey.bb(sid, period, std100),
                () -> Indicators.bollingerSeries(bars, period, stdDevMultiplier)
        );
    }

    /** highest high in [from, toExclusive) */
    public double highest(List<Bar> bars, int from, int toExclusive) {
        return Indicators.highest(bars, from, toExclusive);
    }

    /** lowest low in [from, toExclusive) */
    public double lowest(List<Bar> bars, int from, int toExclusive) {
        return Indicators.lowest(bars, from, toExclusive);
    }

    /** Stochastic %K at index. kPeriod=14, dPeriod=3 */
    public double stochKAt(List<Bar> bars, int kPeriod, int dPeriod, int index) {
        int sid = seriesId(bars);
        Indicators.StochResult r = cache.getOrCompute(
                IndicatorKey.stoch(sid, kPeriod, dPeriod),
                () -> Indicators.stochSeries(bars, kPeriod, dPeriod)
        );
        if (index < 0 || index >= r.k().length) return 50;
        return r.k()[index];
    }

    /** Stochastic %D at index */
    public double stochDAt(List<Bar> bars, int kPeriod, int dPeriod, int index) {
        int sid = seriesId(bars);
        Indicators.StochResult r = cache.getOrCompute(
                IndicatorKey.stoch(sid, kPeriod, dPeriod),
                () -> Indicators.stochSeries(bars, kPeriod, dPeriod)
        );
        if (index < 0 || index >= r.d().length) return 50;
        return r.d()[index];
    }

    /** ROC at index */
    public double rocAt(List<Bar> bars, int period, int index) {
        int sid = seriesId(bars);
        double[] arr = cache.getOrComputeSeries(IndicatorKey.roc(sid, period), () -> Indicators.rocSeries(bars, period));
        if (index < 0 || index >= arr.length) return 0;
        return arr[index];
    }

    /** CCI at index */
    public double cciAt(List<Bar> bars, int period, int index) {
        int sid = seriesId(bars);
        double[] arr = cache.getOrComputeSeries(IndicatorKey.cci(sid, period), () -> Indicators.cciSeries(bars, period));
        if (index < 0 || index >= arr.length) return 0;
        return arr[index];
    }

    /** OBV at index */
    public double obvAt(List<Bar> bars, int index) {
        int sid = seriesId(bars);
        double[] arr = cache.getOrComputeSeries(IndicatorKey.obv(sid), () -> Indicators.obvSeries(bars));
        if (index < 0 || index >= arr.length) return 0;
        return arr[index];
    }

    /** ADX at index */
    public double adxAt(List<Bar> bars, int period, int index) {
        int sid = seriesId(bars);
        double[] arr = cache.getOrComputeSeries(IndicatorKey.adx(sid, period), () -> Indicators.adxSeries(bars, period));
        if (index < 0 || index >= arr.length) return 0;
        return arr[index];
    }

    public IndicatorCache getCache() {
        return cache;
    }
}
