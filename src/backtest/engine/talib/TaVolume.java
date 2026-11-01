package backtest.engine.talib;

/**
 * Volume Indicators — AD / ADOSC / OBV.
 */
final class TaVolume {

    private TaVolume() {
    }

    static double[] AD(double[] high, double[] low, double[] close, double[] volume) {
        TaUtil.requireSameLength(high, low, close, volume);
        int n = high.length;
        double[] out = new double[n];
        double ad = 0.0;
        for (int i = 0; i < n; i++) {
            double tmp = high[i] - low[i];
            if (tmp > 0.0) {
                ad += (((close[i] - low[i]) - (high[i] - close[i])) / tmp) * volume[i];
            }
            out[i] = ad;
        }
        return out;
    }

    static double[] ADOSC(double[] high, double[] low, double[] close, double[] volume,
                          int fastperiod, int slowperiod) {
        TaUtil.requireSameLength(high, low, close, volume);
        int n = high.length;
        double[] out = TaUtil.nan(n);
        int slowestPeriod = Math.max(fastperiod, slowperiod);
        int lookbackTotal = slowestPeriod - 1;
        int startIdx = TaUtil.start(n, lookbackTotal);
        if (startIdx < 0) return out;

        int today = startIdx - lookbackTotal;
        double ad = 0.0;
        double fastk = TaOverlap.perToK(fastperiod);
        double oneMinusFastk = 1.0 - fastk;
        double slowk = TaOverlap.perToK(slowperiod);
        double oneMinusSlowk = 1.0 - slowk;

        ad = accumulate(ad, high, low, close, volume, today++);
        double fastEMA = ad;
        double slowEMA = ad;

        while (today < startIdx) {
            ad = accumulate(ad, high, low, close, volume, today++);
            fastEMA = (fastk * ad) + (oneMinusFastk * fastEMA);
            slowEMA = (slowk * ad) + (oneMinusSlowk * slowEMA);
        }
        int outIdx = startIdx;
        while (today <= n - 1) {
            ad = accumulate(ad, high, low, close, volume, today++);
            fastEMA = (fastk * ad) + (oneMinusFastk * fastEMA);
            slowEMA = (slowk * ad) + (oneMinusSlowk * slowEMA);
            out[outIdx++] = fastEMA - slowEMA;
        }
        return out;
    }

    private static double accumulate(double ad, double[] high, double[] low,
                                     double[] close, double[] volume, int today) {
        double tmp = high[today] - low[today];
        if (tmp > 0.0) {
            ad += (((close[today] - low[today]) - (high[today] - close[today])) / tmp) * volume[today];
        }
        return ad;
    }

    static double[] OBV(double[] real, double[] volume) {
        TaUtil.requireSameLength(real, volume);
        int n = real.length;
        double[] out = new double[n];
        if (n == 0) return out;
        double prevOBV = volume[0];
        double prevReal = real[0];
        for (int i = 0; i < n; i++) {
            double v = real[i];
            if (v > prevReal) prevOBV += volume[i];
            else if (v < prevReal) prevOBV -= volume[i];
            out[i] = prevOBV;
            prevReal = v;
        }
        return out;
    }
}
