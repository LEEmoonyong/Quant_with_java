package backtest.engine.talib;

/**
 * Price Transform + Math Transform + Math Operators.
 *
 * <p>수학 함수들은 lookback 이 0 이라 전 구간에 값이 있다. 전략 조건으로 직접 쓰는 일은 드물지만,
 * 파이썬 쪽에서 쓸 수 있는 것을 여기서 못 고르면 안 되므로 전부 노출한다.
 */
final class TaMath {

    private TaMath() {
    }

    // ------------------------------------------------------------ Price Transform

    static double[] AVGPRICE(double[] open, double[] high, double[] low, double[] close) {
        TaUtil.requireSameLength(open, high, low, close);
        int n = open.length;
        double[] out = new double[n];
        for (int i = 0; i < n; i++) {
            out[i] = (high[i] + low[i] + close[i] + open[i]) / 4.0;
        }
        return out;
    }

    static double[] MEDPRICE(double[] high, double[] low) {
        TaUtil.requireSameLength(high, low);
        int n = high.length;
        double[] out = new double[n];
        for (int i = 0; i < n; i++) out[i] = (high[i] + low[i]) / 2.0;
        return out;
    }

    static double[] TYPPRICE(double[] high, double[] low, double[] close) {
        TaUtil.requireSameLength(high, low, close);
        int n = high.length;
        double[] out = new double[n];
        for (int i = 0; i < n; i++) out[i] = (high[i] + low[i] + close[i]) / 3.0;
        return out;
    }

    static double[] WCLPRICE(double[] high, double[] low, double[] close) {
        TaUtil.requireSameLength(high, low, close);
        int n = high.length;
        double[] out = new double[n];
        for (int i = 0; i < n; i++) out[i] = (high[i] + low[i] + (close[i] * 2.0)) / 4.0;
        return out;
    }

    // ------------------------------------------------------------ Math Transform

    private interface Unary {
        double apply(double v);
    }

    private static double[] map(double[] real, Unary f) {
        int n = real.length;
        double[] out = new double[n];
        for (int i = 0; i < n; i++) out[i] = f.apply(real[i]);
        return out;
    }

    static double[] ACOS(double[] real) { return map(real, Math::acos); }

    static double[] ASIN(double[] real) { return map(real, Math::asin); }

    static double[] ATAN(double[] real) { return map(real, Math::atan); }

    static double[] CEIL(double[] real) { return map(real, Math::ceil); }

    static double[] COS(double[] real) { return map(real, Math::cos); }

    static double[] COSH(double[] real) { return map(real, Math::cosh); }

    static double[] EXP(double[] real) { return map(real, Math::exp); }

    static double[] FLOOR(double[] real) { return map(real, Math::floor); }

    static double[] LN(double[] real) { return map(real, Math::log); }

    static double[] LOG10(double[] real) { return map(real, Math::log10); }

    static double[] SIN(double[] real) { return map(real, Math::sin); }

    static double[] SINH(double[] real) { return map(real, Math::sinh); }

    static double[] SQRT(double[] real) { return map(real, Math::sqrt); }

    static double[] TAN(double[] real) { return map(real, Math::tan); }

    static double[] TANH(double[] real) { return map(real, Math::tanh); }

    // ------------------------------------------------------------ Math Operators (2항)

    private interface Binary {
        double apply(double a, double b);
    }

    private static double[] zip(double[] a, double[] b, Binary f) {
        TaUtil.requireSameLength(a, b);
        int n = a.length;
        double[] out = new double[n];
        for (int i = 0; i < n; i++) out[i] = f.apply(a[i], b[i]);
        return out;
    }

    static double[] ADD(double[] real0, double[] real1) { return zip(real0, real1, Double::sum); }

    static double[] SUB(double[] real0, double[] real1) { return zip(real0, real1, (a, b) -> a - b); }

    static double[] MULT(double[] real0, double[] real1) { return zip(real0, real1, (a, b) -> a * b); }

    static double[] DIV(double[] real0, double[] real1) { return zip(real0, real1, (a, b) -> a / b); }

    // ------------------------------------------------------------ Math Operators (롤링)

    static double[] SUM(double[] real, int timeperiod) {
        TaUtil.requirePeriod(timeperiod, 2, 100000);
        int n = real.length;
        double[] out = TaUtil.nan(n);
        int lookbackTotal = timeperiod - 1;
        int startIdx = TaUtil.start(n, lookbackTotal);
        if (startIdx < 0) return out;

        double periodTotal = 0;
        int trailingIdx = startIdx - lookbackTotal;
        int i = trailingIdx;
        while (i < startIdx) periodTotal += real[i++];
        int outIdx = startIdx;
        do {
            periodTotal += real[i++];
            double tempReal = periodTotal;
            periodTotal -= real[trailingIdx++];
            out[outIdx++] = tempReal;
        } while (i <= n - 1);
        return out;
    }

    static double[] MAX(double[] real, int timeperiod) {
        return extreme(real, timeperiod, true).values;
    }

    static double[] MIN(double[] real, int timeperiod) {
        return extreme(real, timeperiod, false).values;
    }

    static int[] MAXINDEX(double[] real, int timeperiod) {
        return extreme(real, timeperiod, true).indexes;
    }

    static int[] MININDEX(double[] real, int timeperiod) {
        return extreme(real, timeperiod, false).indexes;
    }

    static TaOut.MinMax MINMAX(double[] real, int timeperiod) {
        Extreme mn = extreme(real, timeperiod, false);
        Extreme mx = extreme(real, timeperiod, true);
        return new TaOut.MinMax(mn.values, mx.values);
    }

    static TaOut.MinMaxIndex MINMAXINDEX(double[] real, int timeperiod) {
        Extreme mn = extreme(real, timeperiod, false);
        Extreme mx = extreme(real, timeperiod, true);
        return new TaOut.MinMaxIndex(mn.indexes, mx.indexes);
    }

    private record Extreme(double[] values, int[] indexes) {}

    /**
     * 롤링 최대/최소와 그 인덱스를 한 번에 구한다.
     *
     * <p>TA-Lib 의 tie-break 규칙(같은 값이면 최신 인덱스를 택함: {@code >=} / {@code <=})을
     * 그대로 따라야 MAXINDEX/MININDEX 가 일치한다.
     */
    private static Extreme extreme(double[] real, int timeperiod, boolean max) {
        TaUtil.requirePeriod(timeperiod, 2, 100000);
        int n = real.length;
        double[] values = TaUtil.nan(n);
        int[] indexes = TaUtil.zeros(n);
        int nbInitial = timeperiod - 1;
        int startIdx = TaUtil.start(n, nbInitial);
        if (startIdx < 0) return new Extreme(values, indexes);

        int today = startIdx;
        int trailingIdx = startIdx - nbInitial;
        int bestIdx = -1;
        double best = 0.0;

        while (today <= n - 1) {
            double tmp = real[today];
            if (bestIdx < trailingIdx) {
                bestIdx = trailingIdx;
                best = real[bestIdx];
                int i = bestIdx;
                while (++i <= today) {
                    tmp = real[i];
                    if (max ? tmp > best : tmp < best) {
                        bestIdx = i;
                        best = tmp;
                    }
                }
            } else if (max ? tmp >= best : tmp <= best) {
                bestIdx = today;
                best = tmp;
            }
            values[today] = best;
            indexes[today] = bestIdx;
            trailingIdx++;
            today++;
        }
        return new Extreme(values, indexes);
    }
}
