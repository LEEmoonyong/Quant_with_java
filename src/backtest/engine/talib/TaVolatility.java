package backtest.engine.talib;

/**
 * Volatility Indicators — TRANGE / ATR / NATR.
 */
final class TaVolatility {

    private TaVolatility() {
    }

    static double[] TRANGE(double[] high, double[] low, double[] close) {
        TaUtil.requireSameLength(high, low, close);
        int n = high.length;
        double[] out = TaUtil.nan(n);
        for (int today = 1; today <= n - 1; today++) {
            out[today] = trangeAt(high, low, close, today);
        }
        return out;
    }

    private static double trangeAt(double[] high, double[] low, double[] close, int today) {
        double tempLT = low[today];
        double tempHT = high[today];
        double tempCY = close[today - 1];
        double greatest = tempHT - tempLT;
        double v = Math.abs(tempCY - tempHT);
        if (v > greatest) greatest = v;
        v = Math.abs(tempCY - tempLT);
        if (v > greatest) greatest = v;
        return greatest;
    }

    /** TRANGE 를 [from, n-1] 구간에 대해 compact 로 계산한다. */
    private static double[] trangeBuffer(double[] high, double[] low, double[] close, int from) {
        int n = high.length;
        double[] buf = new double[n - from];
        for (int i = 0; i < buf.length; i++) {
            buf[i] = trangeAt(high, low, close, from + i);
        }
        return buf;
    }

    static double[] ATR(double[] high, double[] low, double[] close, int timeperiod) {
        TaUtil.requireSameLength(high, low, close);
        TaUtil.requirePeriod(timeperiod, 1, 100000);
        int n = high.length;
        if (timeperiod <= 1) return TRANGE(high, low, close);

        double[] out = TaUtil.nan(n);
        int lookbackTotal = timeperiod;
        int startIdx = TaUtil.start(n, lookbackTotal);
        if (startIdx < 0) return out;

        double[] tr = trangeBuffer(high, low, close, startIdx - lookbackTotal + 1);
        double prevATR = TaOverlap.smaCompact(tr, timeperiod - 1, timeperiod - 1, timeperiod).values()[0];

        int today = timeperiod;
        int outIdx = startIdx;
        out[outIdx++] = prevATR;
        int nbATR = n - startIdx;
        while (--nbATR != 0) {
            prevATR *= timeperiod - 1;
            prevATR += tr[today++];
            prevATR /= timeperiod;
            out[outIdx++] = prevATR;
        }
        return out;
    }

    static double[] NATR(double[] high, double[] low, double[] close, int timeperiod) {
        TaUtil.requireSameLength(high, low, close);
        TaUtil.requirePeriod(timeperiod, 1, 100000);
        int n = high.length;
        if (timeperiod <= 1) return TRANGE(high, low, close);

        double[] out = TaUtil.nan(n);
        int lookbackTotal = timeperiod;
        int startIdx = TaUtil.start(n, lookbackTotal);
        if (startIdx < 0) return out;

        double[] tr = trangeBuffer(high, low, close, startIdx - lookbackTotal + 1);
        double prevATR = TaOverlap.smaCompact(tr, timeperiod - 1, timeperiod - 1, timeperiod).values()[0];

        int today = timeperiod;
        int outIdx = startIdx;
        double tempValue = close[today];
        out[outIdx] = TaUtil.isZero(tempValue) ? 0.0 : (prevATR / tempValue) * 100.0;
        outIdx++;

        int nbATR = n - startIdx;
        while (--nbATR != 0) {
            prevATR *= timeperiod - 1;
            prevATR += tr[today++];
            prevATR /= timeperiod;
            tempValue = close[today];
            if (!TaUtil.isZero(tempValue)) {
                out[outIdx] = (prevATR / tempValue) * 100.0;
            } else {
                // TA-Lib 원본은 이 분기에서 outReal[0] 에 쓴다(원본 버그). 값이 갈리지 않도록
                // 같은 동작을 유지한다. 종가가 0 인 봉이 없으면 실행되지 않는 경로다.
                out[startIdx] = 0.0;
            }
            outIdx++;
        }
        return out;
    }
}
