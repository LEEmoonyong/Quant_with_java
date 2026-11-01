package backtest.engine.talib;

import backtest.engine.Bar;

import java.util.List;

/**
 * TA-Lib 호환 지표 라이브러리.
 *
 * <p><b>왜 이렇게 생겼나</b> — 이 백테스터에서 고른 전략은 사람이 파이썬(TA-Lib)으로 옮겨
 * 실행한다. 옮겨 적을 때 틀리지 않으려면 이름·인자 순서·출력이 같아야 한다. 그래서
 * 자바 관례를 깨고 <b>메서드 이름을 대문자로</b> 두었다. 파이썬 코드와 한 글자씩 대응한다.
 *
 * <pre>
 * 파이썬: willr = talib.WILLR(high, low, close, timeperiod=14)
 * 자바  : double[] willr = Ta.WILLR(high, low, close, 14);
 *
 * 파이썬: macd, macdsignal, macdhist = talib.MACD(close, 12, 26, 9)
 * 자바  : var r = Ta.MACD(close, 12, 26, 9);  r.macd(), r.macdsignal(), r.macdhist()
 * </pre>
 *
 * <p><b>출력 규약</b> (파이썬 래퍼와 동일)
 * <ul>
 *   <li>배열 길이는 입력과 같다.</li>
 *   <li>워밍업(lookback) 구간은 실수 출력이면 {@code NaN}, 정수 출력이면 {@code 0}.</li>
 *   <li>{@code out[i]} 는 i 번째 봉 <b>종료 시점</b>의 값이다. 미래 봉을 참조하지 않는다.</li>
 * </ul>
 *
 * <p><b>lookback</b> 은 {@link #lookback(String, double...)} 으로 조회한다. 파이썬이
 * {@code Function(name).lookback} 으로 얻는 값과 같다.
 *
 * <p><b>주의</b> — TA-Lib 의 {@code set_unstable_period()} / {@code set_compatibility()} 는
 * 여기서 지원하지 않는다(전부 기본값 기준). 파이썬 쪽에서도 건드리지 말아야 값이 맞는다.
 *
 * <p>기존 {@link backtest.engine.Indicators} 는 그대로 둔다. 두 계산이 다른 지표가 있으므로
 * 섞어 쓰지 말 것. 차이는 {@code docs/TALIB_COMPATIBILITY.md} 에 정리해 두었다.
 */
public final class Ta {

    private Ta() {
    }

    // ================================================================ Bar 어댑터

    /** {@code List<Bar>} 에서 종가 배열을 뽑는다. */
    public static double[] close(List<Bar> bars) {
        double[] a = new double[bars.size()];
        for (int i = 0; i < a.length; i++) a[i] = bars.get(i).close();
        return a;
    }

    public static double[] open(List<Bar> bars) {
        double[] a = new double[bars.size()];
        for (int i = 0; i < a.length; i++) a[i] = bars.get(i).open();
        return a;
    }

    public static double[] high(List<Bar> bars) {
        double[] a = new double[bars.size()];
        for (int i = 0; i < a.length; i++) a[i] = bars.get(i).high();
        return a;
    }

    public static double[] low(List<Bar> bars) {
        double[] a = new double[bars.size()];
        for (int i = 0; i < a.length; i++) a[i] = bars.get(i).low();
        return a;
    }

    public static double[] volume(List<Bar> bars) {
        double[] a = new double[bars.size()];
        for (int i = 0; i < a.length; i++) a[i] = bars.get(i).volume();
        return a;
    }

    // ================================================================ Overlap Studies

    /** lookback = timeperiod-1 */
    public static double[] SMA(double[] real, int timeperiod) {
        return TaOverlap.SMA(real, timeperiod);
    }

    /** lookback = timeperiod-1. 첫 값은 앞 timeperiod 개의 SMA 로 시드한다. */
    public static double[] EMA(double[] real, int timeperiod) {
        return TaOverlap.EMA(real, timeperiod);
    }

    /** lookback = timeperiod-1 */
    public static double[] WMA(double[] real, int timeperiod) {
        return TaOverlap.WMA(real, timeperiod);
    }

    /** lookback = (timeperiod-1)*2 */
    public static double[] DEMA(double[] real, int timeperiod) {
        return TaOverlap.DEMA(real, timeperiod);
    }

    /** lookback = (timeperiod-1)*3 */
    public static double[] TEMA(double[] real, int timeperiod) {
        return TaOverlap.TEMA(real, timeperiod);
    }

    /** lookback = timeperiod-1 */
    public static double[] TRIMA(double[] real, int timeperiod) {
        return TaOverlap.TRIMA(real, timeperiod);
    }

    /** lookback = timeperiod */
    public static double[] KAMA(double[] real, int timeperiod) {
        return TaOverlap.KAMA(real, timeperiod);
    }

    /** lookback = 6*(timeperiod-1) */
    public static double[] T3(double[] real, int timeperiod, double vfactor) {
        return TaOverlap.T3(real, timeperiod, vfactor);
    }

    /** matype 은 {@link TaMaType} 의 code. lookback 은 종류마다 다르다. */
    public static double[] MA(double[] real, int timeperiod, int matype) {
        return TaOverlap.MA(real, timeperiod, matype);
    }

    /** lookback = MA(timeperiod, matype) 의 lookback */
    public static TaOut.Bands BBANDS(double[] real, int timeperiod,
                                     double nbdevup, double nbdevdn, int matype) {
        return TaOverlap.BBANDS(real, timeperiod, nbdevup, nbdevdn, matype);
    }

    /** lookback = timeperiod-1 */
    public static TaOut.Bands ACCBANDS(double[] high, double[] low, double[] close, int timeperiod) {
        return TaOverlap.ACCBANDS(high, low, close, timeperiod);
    }

    /** lookback = timeperiod-1 */
    public static double[] MIDPOINT(double[] real, int timeperiod) {
        return TaOverlap.MIDPOINT(real, timeperiod);
    }

    /** lookback = timeperiod-1 */
    public static double[] MIDPRICE(double[] high, double[] low, int timeperiod) {
        return TaOverlap.MIDPRICE(high, low, timeperiod);
    }

    /** lookback = 1 */
    public static double[] SAR(double[] high, double[] low, double acceleration, double maximum) {
        return TaOverlap.SAR(high, low, acceleration, maximum);
    }

    /** lookback = 1. 숏 구간은 음수로 나온다(TA-Lib 규약). */
    public static double[] SAREXT(double[] high, double[] low,
                                  double startvalue, double offsetonreverse,
                                  double accelerationinitlong, double accelerationlong,
                                  double accelerationmaxlong,
                                  double accelerationinitshort, double accelerationshort,
                                  double accelerationmaxshort) {
        return TaOverlap.SAREXT(high, low, startvalue, offsetonreverse,
                accelerationinitlong, accelerationlong, accelerationmaxlong,
                accelerationinitshort, accelerationshort, accelerationmaxshort);
    }

    /** lookback = 32 */
    public static TaOut.Mama MAMA(double[] real, double fastlimit, double slowlimit) {
        return TaCycle.MAMA(real, fastlimit, slowlimit);
    }

    /** lookback = 63 */
    public static double[] HT_TRENDLINE(double[] real) {
        return TaCycle.HT_TRENDLINE(real);
    }

    // ================================================================ Momentum Indicators

    /** lookback = 2*timeperiod-1 */
    public static double[] ADX(double[] high, double[] low, double[] close, int timeperiod) {
        return TaMomentum.ADX(high, low, close, timeperiod);
    }

    /** lookback = 3*timeperiod-2 */
    public static double[] ADXR(double[] high, double[] low, double[] close, int timeperiod) {
        return TaMomentum.ADXR(high, low, close, timeperiod);
    }

    /** lookback = MA(max(fast,slow), matype) 의 lookback */
    public static double[] APO(double[] real, int fastperiod, int slowperiod, int matype) {
        return TaMomentum.APO(real, fastperiod, slowperiod, matype);
    }

    /** lookback = timeperiod */
    public static TaOut.Aroon AROON(double[] high, double[] low, int timeperiod) {
        return TaMomentum.AROON(high, low, timeperiod);
    }

    /** lookback = timeperiod */
    public static double[] AROONOSC(double[] high, double[] low, int timeperiod) {
        return TaMomentum.AROONOSC(high, low, timeperiod);
    }

    /** lookback = 0 */
    public static double[] BOP(double[] open, double[] high, double[] low, double[] close) {
        return TaMomentum.BOP(open, high, low, close);
    }

    /** lookback = timeperiod-1 */
    public static double[] CCI(double[] high, double[] low, double[] close, int timeperiod) {
        return TaMomentum.CCI(high, low, close, timeperiod);
    }

    /** lookback = timeperiod. Wilder 평활. */
    public static double[] CMO(double[] real, int timeperiod) {
        return TaMomentum.CMO(real, timeperiod);
    }

    /** lookback = timeperiod */
    public static double[] DX(double[] high, double[] low, double[] close, int timeperiod) {
        return TaMomentum.DX(high, low, close, timeperiod);
    }

    /** lookback = timeperiod-1 */
    public static double[] IMI(double[] open, double[] close, int timeperiod) {
        return TaMomentum.IMI(open, close, timeperiod);
    }

    /** lookback = EMA(slowperiod) + EMA(signalperiod) 의 lookback 합 */
    public static TaOut.Macd MACD(double[] real, int fastperiod, int slowperiod, int signalperiod) {
        return TaMomentum.MACD(real, fastperiod, slowperiod, signalperiod);
    }

    /** MA 종류를 지정하는 MACD */
    public static TaOut.Macd MACDEXT(double[] real, int fastperiod, int fastmatype,
                                     int slowperiod, int slowmatype,
                                     int signalperiod, int signalmatype) {
        return TaMomentum.MACDEXT(real, fastperiod, fastmatype, slowperiod, slowmatype,
                signalperiod, signalmatype);
    }

    /** 12/26 고정 계수 MACD. lookback = 25 + signalperiod-1 */
    public static TaOut.Macd MACDFIX(double[] real, int signalperiod) {
        return TaMomentum.MACDFIX(real, signalperiod);
    }

    /** lookback = timeperiod */
    public static double[] MFI(double[] high, double[] low, double[] close, double[] volume,
                               int timeperiod) {
        return TaMomentum.MFI(high, low, close, volume, timeperiod);
    }

    /** lookback = timeperiod */
    public static double[] MINUS_DI(double[] high, double[] low, double[] close, int timeperiod) {
        return TaMomentum.MINUS_DI(high, low, close, timeperiod);
    }

    /** lookback = timeperiod-1 */
    public static double[] MINUS_DM(double[] high, double[] low, int timeperiod) {
        return TaMomentum.MINUS_DM(high, low, timeperiod);
    }

    /** lookback = timeperiod */
    public static double[] MOM(double[] real, int timeperiod) {
        return TaMomentum.MOM(real, timeperiod);
    }

    /** lookback = timeperiod */
    public static double[] PLUS_DI(double[] high, double[] low, double[] close, int timeperiod) {
        return TaMomentum.PLUS_DI(high, low, close, timeperiod);
    }

    /** lookback = timeperiod-1 */
    public static double[] PLUS_DM(double[] high, double[] low, int timeperiod) {
        return TaMomentum.PLUS_DM(high, low, timeperiod);
    }

    /** lookback = MA(max(fast,slow), matype) 의 lookback */
    public static double[] PPO(double[] real, int fastperiod, int slowperiod, int matype) {
        return TaMomentum.PPO(real, fastperiod, slowperiod, matype);
    }

    /** lookback = timeperiod */
    public static double[] ROC(double[] real, int timeperiod) {
        return TaMomentum.ROC(real, timeperiod);
    }

    /** lookback = timeperiod */
    public static double[] ROCP(double[] real, int timeperiod) {
        return TaMomentum.ROCP(real, timeperiod);
    }

    /** lookback = timeperiod */
    public static double[] ROCR(double[] real, int timeperiod) {
        return TaMomentum.ROCR(real, timeperiod);
    }

    /** lookback = timeperiod */
    public static double[] ROCR100(double[] real, int timeperiod) {
        return TaMomentum.ROCR100(real, timeperiod);
    }

    /** lookback = timeperiod. Wilder 평활. */
    public static double[] RSI(double[] real, int timeperiod) {
        return TaMomentum.RSI(real, timeperiod);
    }

    /** lookback = (fastk_period-1) + MA(slowk) + MA(slowd) 의 lookback 합 */
    public static TaOut.Stoch STOCH(double[] high, double[] low, double[] close,
                                    int fastk_period, int slowk_period, int slowk_matype,
                                    int slowd_period, int slowd_matype) {
        return TaMomentum.STOCH(high, low, close, fastk_period,
                slowk_period, slowk_matype, slowd_period, slowd_matype);
    }

    /** lookback = (fastk_period-1) + MA(fastd) 의 lookback */
    public static TaOut.StochF STOCHF(double[] high, double[] low, double[] close,
                                      int fastk_period, int fastd_period, int fastd_matype) {
        return TaMomentum.STOCHF(high, low, close, fastk_period, fastd_period, fastd_matype);
    }

    /** lookback = RSI(timeperiod) + STOCHF 의 lookback */
    public static TaOut.StochF STOCHRSI(double[] real, int timeperiod,
                                        int fastk_period, int fastd_period, int fastd_matype) {
        return TaMomentum.STOCHRSI(real, timeperiod, fastk_period, fastd_period, fastd_matype);
    }

    /** lookback = 3*(timeperiod-1) + 1 */
    public static double[] TRIX(double[] real, int timeperiod) {
        return TaMomentum.TRIX(real, timeperiod);
    }

    /** lookback = max(timeperiod1, timeperiod2, timeperiod3) */
    public static double[] ULTOSC(double[] high, double[] low, double[] close,
                                  int timeperiod1, int timeperiod2, int timeperiod3) {
        return TaMomentum.ULTOSC(high, low, close, timeperiod1, timeperiod2, timeperiod3);
    }

    /** lookback = timeperiod-1 */
    public static double[] WILLR(double[] high, double[] low, double[] close, int timeperiod) {
        return TaMomentum.WILLR(high, low, close, timeperiod);
    }

    // ================================================================ Volatility

    /** lookback = 1 */
    public static double[] TRANGE(double[] high, double[] low, double[] close) {
        return TaVolatility.TRANGE(high, low, close);
    }

    /** lookback = timeperiod. Wilder 평활. */
    public static double[] ATR(double[] high, double[] low, double[] close, int timeperiod) {
        return TaVolatility.ATR(high, low, close, timeperiod);
    }

    /** lookback = timeperiod. ATR 을 종가로 나눈 백분율. */
    public static double[] NATR(double[] high, double[] low, double[] close, int timeperiod) {
        return TaVolatility.NATR(high, low, close, timeperiod);
    }

    // ================================================================ Volume

    /** lookback = 0 */
    public static double[] AD(double[] high, double[] low, double[] close, double[] volume) {
        return TaVolume.AD(high, low, close, volume);
    }

    /** lookback = EMA(max(fast,slow)) 의 lookback */
    public static double[] ADOSC(double[] high, double[] low, double[] close, double[] volume,
                                 int fastperiod, int slowperiod) {
        return TaVolume.ADOSC(high, low, close, volume, fastperiod, slowperiod);
    }

    /** lookback = 0 */
    public static double[] OBV(double[] real, double[] volume) {
        return TaVolume.OBV(real, volume);
    }

    // ================================================================ Price Transform

    /** lookback = 0 */
    public static double[] AVGPRICE(double[] open, double[] high, double[] low, double[] close) {
        return TaMath.AVGPRICE(open, high, low, close);
    }

    /** lookback = 0 */
    public static double[] MEDPRICE(double[] high, double[] low) {
        return TaMath.MEDPRICE(high, low);
    }

    /** lookback = 0 */
    public static double[] TYPPRICE(double[] high, double[] low, double[] close) {
        return TaMath.TYPPRICE(high, low, close);
    }

    /** lookback = 0 */
    public static double[] WCLPRICE(double[] high, double[] low, double[] close) {
        return TaMath.WCLPRICE(high, low, close);
    }

    // ================================================================ Statistic Functions

    /** lookback = timeperiod */
    public static double[] BETA(double[] real0, double[] real1, int timeperiod) {
        return TaStat.BETA(real0, real1, timeperiod);
    }

    /** lookback = timeperiod-1 */
    public static double[] CORREL(double[] real0, double[] real1, int timeperiod) {
        return TaStat.CORREL(real0, real1, timeperiod);
    }

    /** lookback = timeperiod-1 */
    public static double[] LINEARREG(double[] real, int timeperiod) {
        return TaStat.LINEARREG(real, timeperiod);
    }

    /** lookback = timeperiod-1. 단위는 도(degree). */
    public static double[] LINEARREG_ANGLE(double[] real, int timeperiod) {
        return TaStat.LINEARREG_ANGLE(real, timeperiod);
    }

    /** lookback = timeperiod-1 */
    public static double[] LINEARREG_INTERCEPT(double[] real, int timeperiod) {
        return TaStat.LINEARREG_INTERCEPT(real, timeperiod);
    }

    /** lookback = timeperiod-1 */
    public static double[] LINEARREG_SLOPE(double[] real, int timeperiod) {
        return TaStat.LINEARREG_SLOPE(real, timeperiod);
    }

    /** lookback = timeperiod-1 */
    public static double[] STDDEV(double[] real, int timeperiod, double nbdev) {
        return TaStat.STDDEV(real, timeperiod, nbdev);
    }

    /** lookback = timeperiod-1 */
    public static double[] TSF(double[] real, int timeperiod) {
        return TaStat.TSF(real, timeperiod);
    }

    /** lookback = timeperiod-1. TA-Lib 은 nbdev 를 무시한다(모집단 분산). */
    public static double[] VAR(double[] real, int timeperiod, double nbdev) {
        return TaStat.VAR(real, timeperiod, nbdev);
    }

    /** lookback = timeperiod-1 */
    public static double[] AVGDEV(double[] real, int timeperiod) {
        return TaStat.AVGDEV(real, timeperiod);
    }

    // ================================================================ Math Transform

    public static double[] ACOS(double[] real) { return TaMath.ACOS(real); }

    public static double[] ASIN(double[] real) { return TaMath.ASIN(real); }

    public static double[] ATAN(double[] real) { return TaMath.ATAN(real); }

    public static double[] CEIL(double[] real) { return TaMath.CEIL(real); }

    public static double[] COS(double[] real) { return TaMath.COS(real); }

    public static double[] COSH(double[] real) { return TaMath.COSH(real); }

    public static double[] EXP(double[] real) { return TaMath.EXP(real); }

    public static double[] FLOOR(double[] real) { return TaMath.FLOOR(real); }

    public static double[] LN(double[] real) { return TaMath.LN(real); }

    public static double[] LOG10(double[] real) { return TaMath.LOG10(real); }

    public static double[] SIN(double[] real) { return TaMath.SIN(real); }

    public static double[] SINH(double[] real) { return TaMath.SINH(real); }

    public static double[] SQRT(double[] real) { return TaMath.SQRT(real); }

    public static double[] TAN(double[] real) { return TaMath.TAN(real); }

    public static double[] TANH(double[] real) { return TaMath.TANH(real); }

    // ================================================================ Math Operators

    public static double[] ADD(double[] real0, double[] real1) { return TaMath.ADD(real0, real1); }

    public static double[] SUB(double[] real0, double[] real1) { return TaMath.SUB(real0, real1); }

    public static double[] MULT(double[] real0, double[] real1) { return TaMath.MULT(real0, real1); }

    public static double[] DIV(double[] real0, double[] real1) { return TaMath.DIV(real0, real1); }

    /** lookback = timeperiod-1 */
    public static double[] SUM(double[] real, int timeperiod) { return TaMath.SUM(real, timeperiod); }

    /** lookback = timeperiod-1 */
    public static double[] MAX(double[] real, int timeperiod) { return TaMath.MAX(real, timeperiod); }

    /** lookback = timeperiod-1 */
    public static double[] MIN(double[] real, int timeperiod) { return TaMath.MIN(real, timeperiod); }

    /** lookback = timeperiod-1. 최대값의 <b>절대 인덱스</b>를 돌려준다. */
    public static int[] MAXINDEX(double[] real, int timeperiod) { return TaMath.MAXINDEX(real, timeperiod); }

    /** lookback = timeperiod-1 */
    public static int[] MININDEX(double[] real, int timeperiod) { return TaMath.MININDEX(real, timeperiod); }

    /** lookback = timeperiod-1 */
    public static TaOut.MinMax MINMAX(double[] real, int timeperiod) { return TaMath.MINMAX(real, timeperiod); }

    /** lookback = timeperiod-1 */
    public static TaOut.MinMaxIndex MINMAXINDEX(double[] real, int timeperiod) {
        return TaMath.MINMAXINDEX(real, timeperiod);
    }

    // ================================================================ Cycle Indicators

    /** lookback = 32 */
    public static double[] HT_DCPERIOD(double[] real) { return TaCycle.HT_DCPERIOD(real); }

    /** lookback = 63 */
    public static double[] HT_DCPHASE(double[] real) { return TaCycle.HT_DCPHASE(real); }

    /** lookback = 32 */
    public static TaOut.Phasor HT_PHASOR(double[] real) { return TaCycle.HT_PHASOR(real); }

    /** lookback = 63 */
    public static TaOut.Sine HT_SINE(double[] real) { return TaCycle.HT_SINE(real); }

    /** lookback = 63. 추세 1 / 사이클 0 */
    public static int[] HT_TRENDMODE(double[] real) { return TaCycle.HT_TRENDMODE(real); }

    // ================================================================ Pattern Recognition
    // 전부 출력 규약이 같다: 패턴 없음 0, 강세 +100, 약세 -100.

    public static int[] CDL2CROWS(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDL2CROWS();
    }

    public static int[] CDL3BLACKCROWS(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDL3BLACKCROWS();
    }

    public static int[] CDL3INSIDE(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDL3INSIDE();
    }

    public static int[] CDL3LINESTRIKE(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDL3LINESTRIKE();
    }

    public static int[] CDL3OUTSIDE(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDL3OUTSIDE();
    }

    public static int[] CDL3STARSINSOUTH(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDL3STARSINSOUTH();
    }

    public static int[] CDL3WHITESOLDIERS(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDL3WHITESOLDIERS();
    }

    public static int[] CDLABANDONEDBABY(double[] open, double[] high, double[] low, double[] close,
                                         double penetration) {
        return new TaCandle(open, high, low, close).CDLABANDONEDBABY(penetration);
    }

    public static int[] CDLADVANCEBLOCK(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLADVANCEBLOCK();
    }

    public static int[] CDLBELTHOLD(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLBELTHOLD();
    }

    public static int[] CDLBREAKAWAY(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLBREAKAWAY();
    }

    public static int[] CDLCLOSINGMARUBOZU(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLCLOSINGMARUBOZU();
    }

    public static int[] CDLCONCEALBABYSWALL(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLCONCEALBABYSWALL();
    }

    public static int[] CDLCOUNTERATTACK(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLCOUNTERATTACK();
    }

    public static int[] CDLDARKCLOUDCOVER(double[] open, double[] high, double[] low, double[] close,
                                          double penetration) {
        return new TaCandle(open, high, low, close).CDLDARKCLOUDCOVER(penetration);
    }

    public static int[] CDLDOJI(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLDOJI();
    }

    public static int[] CDLDOJISTAR(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLDOJISTAR();
    }

    public static int[] CDLDRAGONFLYDOJI(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLDRAGONFLYDOJI();
    }

    public static int[] CDLENGULFING(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLENGULFING();
    }

    public static int[] CDLEVENINGDOJISTAR(double[] open, double[] high, double[] low, double[] close,
                                           double penetration) {
        return new TaCandle(open, high, low, close).CDLEVENINGDOJISTAR(penetration);
    }

    public static int[] CDLEVENINGSTAR(double[] open, double[] high, double[] low, double[] close,
                                       double penetration) {
        return new TaCandle(open, high, low, close).CDLEVENINGSTAR(penetration);
    }

    public static int[] CDLGAPSIDESIDEWHITE(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLGAPSIDESIDEWHITE();
    }

    public static int[] CDLGRAVESTONEDOJI(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLGRAVESTONEDOJI();
    }

    public static int[] CDLHAMMER(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLHAMMER();
    }

    public static int[] CDLHANGINGMAN(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLHANGINGMAN();
    }

    public static int[] CDLHARAMI(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLHARAMI();
    }

    public static int[] CDLHARAMICROSS(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLHARAMICROSS();
    }

    public static int[] CDLHIGHWAVE(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLHIGHWAVE();
    }

    public static int[] CDLHIKKAKE(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLHIKKAKE();
    }

    public static int[] CDLHIKKAKEMOD(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLHIKKAKEMOD();
    }

    public static int[] CDLHOMINGPIGEON(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLHOMINGPIGEON();
    }

    public static int[] CDLIDENTICAL3CROWS(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLIDENTICAL3CROWS();
    }

    public static int[] CDLINNECK(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLINNECK();
    }

    public static int[] CDLINVERTEDHAMMER(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLINVERTEDHAMMER();
    }

    public static int[] CDLKICKING(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLKICKING();
    }

    public static int[] CDLKICKINGBYLENGTH(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLKICKINGBYLENGTH();
    }

    public static int[] CDLLADDERBOTTOM(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLLADDERBOTTOM();
    }

    public static int[] CDLLONGLEGGEDDOJI(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLLONGLEGGEDDOJI();
    }

    public static int[] CDLLONGLINE(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLLONGLINE();
    }

    public static int[] CDLMARUBOZU(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLMARUBOZU();
    }

    public static int[] CDLMATCHINGLOW(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLMATCHINGLOW();
    }

    public static int[] CDLMATHOLD(double[] open, double[] high, double[] low, double[] close,
                                   double penetration) {
        return new TaCandle(open, high, low, close).CDLMATHOLD(penetration);
    }

    public static int[] CDLMORNINGDOJISTAR(double[] open, double[] high, double[] low, double[] close,
                                           double penetration) {
        return new TaCandle(open, high, low, close).CDLMORNINGDOJISTAR(penetration);
    }

    public static int[] CDLMORNINGSTAR(double[] open, double[] high, double[] low, double[] close,
                                       double penetration) {
        return new TaCandle(open, high, low, close).CDLMORNINGSTAR(penetration);
    }

    public static int[] CDLONNECK(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLONNECK();
    }

    public static int[] CDLPIERCING(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLPIERCING();
    }

    public static int[] CDLRICKSHAWMAN(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLRICKSHAWMAN();
    }

    public static int[] CDLRISEFALL3METHODS(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLRISEFALL3METHODS();
    }

    public static int[] CDLSEPARATINGLINES(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLSEPARATINGLINES();
    }

    public static int[] CDLSHOOTINGSTAR(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLSHOOTINGSTAR();
    }

    public static int[] CDLSHORTLINE(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLSHORTLINE();
    }

    public static int[] CDLSPINNINGTOP(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLSPINNINGTOP();
    }

    public static int[] CDLSTALLEDPATTERN(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLSTALLEDPATTERN();
    }

    public static int[] CDLSTICKSANDWICH(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLSTICKSANDWICH();
    }

    public static int[] CDLTAKURI(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLTAKURI();
    }

    public static int[] CDLTASUKIGAP(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLTASUKIGAP();
    }

    public static int[] CDLTHRUSTING(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLTHRUSTING();
    }

    public static int[] CDLTRISTAR(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLTRISTAR();
    }

    public static int[] CDLUNIQUE3RIVER(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLUNIQUE3RIVER();
    }

    public static int[] CDLUPSIDEGAP2CROWS(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLUPSIDEGAP2CROWS();
    }

    public static int[] CDLXSIDEGAP3METHODS(double[] open, double[] high, double[] low, double[] close) {
        return new TaCandle(open, high, low, close).CDLXSIDEGAP3METHODS();
    }

    // ================================================================ lookback

    /**
     * 함수의 워밍업 길이. 파이썬 {@code Function(name).lookback} 과 같은 값이다.
     *
     * <p>{@code out[lookback]} 이 첫 유효값이고 그 앞은 NaN(정수 출력이면 0)이다.
     * 신호 시점을 자바와 파이썬에서 맞추려면 이 값을 기준으로 잡아야 한다.
     *
     * @param name   TA-Lib 함수 이름 (대문자)
     * @param params 해당 함수의 선택 파라미터를 <b>선언 순서대로</b>. 정수 파라미터도 double 로 넘긴다.
     */
    public static int lookback(String name, double... params) {
        return TaLookback.of(name, params);
    }
}
