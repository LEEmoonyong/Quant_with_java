package backtest.engine.talib;

/**
 * Statistic Functions — 분산/표준편차/회귀/상관.
 */
final class TaStat {

    private TaStat() {
    }

    // ------------------------------------------------------------ VAR / STDDEV

    /** TA-Lib {@code TA_INT_VAR}. 모집단 분산(n 으로 나눔). */
    static TaCompact varCompact(double[] in, int startIdx, int endIdx, int period) {
        int nbInitialElementNeeded = period - 1;
        if (startIdx < nbInitialElementNeeded) startIdx = nbInitialElementNeeded;
        if (startIdx > endIdx) return TaCompact.EMPTY;

        double periodTotal1 = 0, periodTotal2 = 0;
        int trailingIdx = startIdx - nbInitialElementNeeded;
        int i = trailingIdx;
        if (period > 1) {
            while (i < startIdx) {
                double tempReal = in[i++];
                periodTotal1 += tempReal;
                tempReal *= tempReal;
                periodTotal2 += tempReal;
            }
        }
        double[] out = new double[endIdx - startIdx + 1];
        int outIdx = 0;
        do {
            double tempReal = in[i++];
            periodTotal1 += tempReal;
            tempReal *= tempReal;
            periodTotal2 += tempReal;
            double meanValue1 = periodTotal1 / period;
            double meanValue2 = periodTotal2 / period;
            tempReal = in[trailingIdx++];
            periodTotal1 -= tempReal;
            tempReal *= tempReal;
            periodTotal2 -= tempReal;
            out[outIdx++] = meanValue2 - meanValue1 * meanValue1;
        } while (i <= endIdx);
        return new TaCompact(startIdx, out);
    }

    /**
     * TA-Lib {@code TA_VAR} 은 {@code optInNbDev} 를 <b>쓰지 않는다</b>(분산은 항상 nbdev=1 기준).
     * 인자는 TA-Lib 시그니처를 맞추기 위해 남겨 둔다.
     */
    static double[] VAR(double[] real, int timeperiod, double nbdev) {
        TaUtil.requirePeriod(timeperiod, 1, 100000);
        return varCompact(real, 0, real.length - 1, timeperiod).expand(real.length);
    }

    static TaCompact stddevCompact(double[] in, int startIdx, int endIdx, int period, double nbdev) {
        TaCompact v = varCompact(in, startIdx, endIdx, period);
        double[] out = v.values();
        for (int i = 0; i < out.length; i++) {
            double tempReal = out[i];
            out[i] = TaUtil.isZeroOrNeg(tempReal) ? 0.0
                    : (nbdev != 1.0 ? Math.sqrt(tempReal) * nbdev : Math.sqrt(tempReal));
        }
        return v;
    }

    static double[] STDDEV(double[] real, int timeperiod, double nbdev) {
        TaUtil.requirePeriod(timeperiod, 1, 100000);
        return stddevCompact(real, 0, real.length - 1, timeperiod, nbdev).expand(real.length);
    }

    /**
     * TA-Lib {@code TA_INT_stddev_using_precalc_ma}. BBANDS(matype=SMA) 전용 최적화 경로로,
     * 이미 계산된 이동평균을 재활용한다. 일반 STDDEV 와 부동소수점 결과가 미세하게 다를 수 있어
     * TA-Lib 이 하는 대로 이 경로를 그대로 유지해야 값이 맞는다.
     */
    static void stddevUsingPrecalcMa(double[] real, TaCompact movAvg, int timePeriod, double[] output) {
        int startSum = 1 + movAvg.begIdx() - timePeriod;
        int endSum = movAvg.begIdx();
        double periodTotal2 = 0;
        for (int i = startSum; i < endSum; i++) {
            double tempReal = real[i];
            periodTotal2 += tempReal * tempReal;
        }
        for (int outIdx = 0; outIdx < movAvg.size(); outIdx++, startSum++, endSum++) {
            double tempReal = real[endSum];
            periodTotal2 += tempReal * tempReal;
            double meanValue2 = periodTotal2 / timePeriod;

            tempReal = real[startSum];
            periodTotal2 -= tempReal * tempReal;

            tempReal = movAvg.values()[outIdx];
            meanValue2 -= tempReal * tempReal;

            output[outIdx] = TaUtil.isZeroOrNeg(meanValue2) ? 0.0 : Math.sqrt(meanValue2);
        }
    }

    // ------------------------------------------------------------ 선형회귀 4종 + TSF

    /** LINEARREG / TSF / SLOPE / INTERCEPT / ANGLE 이 공유하는 골격. */
    private interface RegOut {
        double value(double m, double b, int period);
    }

    private static double[] linearReg(double[] real, int period, RegOut f) {
        TaUtil.requirePeriod(period, 2, 100000);
        int n = real.length;
        double[] out = TaUtil.nan(n);
        int startIdx = TaUtil.start(n, period - 1);
        if (startIdx < 0) return out;

        double sumX = period * (period - 1) * 0.5;
        double sumXSqr = (double) (period * (period - 1) * (2 * period - 1)) / 6;
        double divisor = sumX * sumX - period * sumXSqr;

        for (int today = startIdx; today <= n - 1; today++) {
            double sumXY = 0, sumY = 0;
            for (int i = period; i-- != 0; ) {
                double v = real[today - i];
                sumY += v;
                sumXY += (double) i * v;
            }
            double m = (period * sumXY - sumX * sumY) / divisor;
            double b = (sumY - m * sumX) / period;
            out[today] = f.value(m, b, period);
        }
        return out;
    }

    static double[] LINEARREG(double[] real, int timeperiod) {
        return linearReg(real, timeperiod, (m, b, p) -> b + m * (p - 1));
    }

    static double[] TSF(double[] real, int timeperiod) {
        return linearReg(real, timeperiod, (m, b, p) -> b + m * p);
    }

    static double[] LINEARREG_SLOPE(double[] real, int timeperiod) {
        return linearReg(real, timeperiod, (m, b, p) -> m);
    }

    static double[] LINEARREG_INTERCEPT(double[] real, int timeperiod) {
        return linearReg(real, timeperiod, (m, b, p) -> b);
    }

    static double[] LINEARREG_ANGLE(double[] real, int timeperiod) {
        return linearReg(real, timeperiod, (m, b, p) -> Math.atan(m) * (180.0 / Math.PI));
    }

    // ------------------------------------------------------------ CORREL

    static double[] CORREL(double[] real0, double[] real1, int timeperiod) {
        TaUtil.requireSameLength(real0, real1);
        TaUtil.requirePeriod(timeperiod, 1, 100000);
        int n = real0.length;
        double[] out = TaUtil.nan(n);
        int lookbackTotal = timeperiod - 1;
        int startIdx = TaUtil.start(n, lookbackTotal);
        if (startIdx < 0) return out;

        int trailingIdx = startIdx - lookbackTotal;
        double sumXY = 0, sumX = 0, sumY = 0, sumX2 = 0, sumY2 = 0;
        int today;
        for (today = trailingIdx; today <= startIdx; today++) {
            double x = real0[today];
            sumX += x;
            sumX2 += x * x;
            double y = real1[today];
            sumXY += x * y;
            sumY += y;
            sumY2 += y * y;
        }
        double trailingX = real0[trailingIdx];
        double trailingY = real1[trailingIdx++];
        double tempReal = (sumX2 - ((sumX * sumX) / timeperiod)) * (sumY2 - ((sumY * sumY) / timeperiod));
        out[startIdx] = TaUtil.isZeroOrNeg(tempReal) ? 0.0
                : (sumXY - ((sumX * sumY) / timeperiod)) / Math.sqrt(tempReal);

        int outIdx = startIdx + 1;
        while (today <= n - 1) {
            sumX -= trailingX;
            sumX2 -= trailingX * trailingX;
            sumXY -= trailingX * trailingY;
            sumY -= trailingY;
            sumY2 -= trailingY * trailingY;

            double x = real0[today];
            sumX += x;
            sumX2 += x * x;
            double y = real1[today++];
            sumXY += x * y;
            sumY += y;
            sumY2 += y * y;

            trailingX = real0[trailingIdx];
            trailingY = real1[trailingIdx++];
            tempReal = (sumX2 - ((sumX * sumX) / timeperiod)) * (sumY2 - ((sumY * sumY) / timeperiod));
            out[outIdx++] = TaUtil.isZeroOrNeg(tempReal) ? 0.0
                    : (sumXY - ((sumX * sumY) / timeperiod)) / Math.sqrt(tempReal);
        }
        return out;
    }

    // ------------------------------------------------------------ BETA

    static double[] BETA(double[] real0, double[] real1, int timeperiod) {
        TaUtil.requireSameLength(real0, real1);
        TaUtil.requirePeriod(timeperiod, 1, 100000);
        int n = real0.length;
        double[] out = TaUtil.nan(n);
        // BETA 만 lookback 이 period-1 이 아니라 period 다 (변화율을 쓰기 때문).
        int startIdx = TaUtil.start(n, timeperiod);
        if (startIdx < 0) return out;

        double sXX = 0, sXY = 0, sX = 0, sY = 0;
        int trailingIdx = startIdx - timeperiod;
        double lastPriceX = real0[trailingIdx];
        double trailingLastPriceX = lastPriceX;
        double lastPriceY = real1[trailingIdx];
        double trailingLastPriceY = lastPriceY;

        int i = ++trailingIdx;
        while (i < startIdx) {
            double tmp = real0[i];
            double x = TaUtil.isZero(lastPriceX) ? 0.0 : (tmp - lastPriceX) / lastPriceX;
            lastPriceX = tmp;
            tmp = real1[i++];
            double y = TaUtil.isZero(lastPriceY) ? 0.0 : (tmp - lastPriceY) / lastPriceY;
            lastPriceY = tmp;
            sXX += x * x;
            sXY += x * y;
            sX += x;
            sY += y;
        }
        int outIdx = startIdx;
        double nd = timeperiod;
        do {
            double tmp = real0[i];
            double x = TaUtil.isZero(lastPriceX) ? 0.0 : (tmp - lastPriceX) / lastPriceX;
            lastPriceX = tmp;
            tmp = real1[i++];
            double y = TaUtil.isZero(lastPriceY) ? 0.0 : (tmp - lastPriceY) / lastPriceY;
            lastPriceY = tmp;
            sXX += x * x;
            sXY += x * y;
            sX += x;
            sY += y;

            tmp = real0[trailingIdx];
            x = TaUtil.isZero(trailingLastPriceX) ? 0.0 : (tmp - trailingLastPriceX) / trailingLastPriceX;
            trailingLastPriceX = tmp;
            tmp = real1[trailingIdx++];
            y = TaUtil.isZero(trailingLastPriceY) ? 0.0 : (tmp - trailingLastPriceY) / trailingLastPriceY;
            trailingLastPriceY = tmp;

            double tmpReal = (nd * sXX) - (sX * sX);
            out[outIdx++] = TaUtil.isZero(tmpReal) ? 0.0 : ((nd * sXY) - (sX * sY)) / tmpReal;

            sXX -= x * x;
            sXY -= x * y;
            sX -= x;
            sY -= y;
        } while (i <= n - 1);
        return out;
    }

    // ------------------------------------------------------------ AVGDEV

    static double[] AVGDEV(double[] real, int timeperiod) {
        TaUtil.requirePeriod(timeperiod, 2, 100000);
        int n = real.length;
        double[] out = TaUtil.nan(n);
        int startIdx = TaUtil.start(n, timeperiod - 1);
        if (startIdx < 0) return out;

        for (int today = startIdx; today <= n - 1; today++) {
            double todaySum = 0.0;
            for (int i = 0; i < timeperiod; i++) todaySum += real[today - i];
            double todayDev = 0.0;
            for (int i = 0; i < timeperiod; i++) {
                todayDev += Math.abs(real[today - i] - todaySum / timeperiod);
            }
            out[today] = todayDev / timeperiod;
        }
        return out;
    }
}
