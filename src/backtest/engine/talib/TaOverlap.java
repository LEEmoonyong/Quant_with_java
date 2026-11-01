package backtest.engine.talib;

/**
 * Overlap Studies — 이동평균 계열과 밴드.
 *
 * <p>TA-Lib C 소스(ta_func)의 알고리즘을 그대로 옮겼다. 특히 누산 순서(롤링 합)까지
 * 맞춘 이유는, 순진하게 매번 다시 더하면 부동소수점 결과가 미세하게 갈리기 때문이다.
 *
 * <p>공개 API 는 {@link Ta} 이고 이 클래스는 그 구현이다.
 */
final class TaOverlap {

    private TaOverlap() {
    }

    /** TA-Lib {@code PER_TO_K} */
    static double perToK(int period) {
        return 2.0 / (period + 1.0);
    }

    // ------------------------------------------------------------ SMA

    /** TA-Lib {@code TA_INT_SMA} */
    static TaCompact smaCompact(double[] in, int startIdx, int endIdx, int period) {
        int lookback = period - 1;
        if (startIdx < lookback) startIdx = lookback;
        if (startIdx > endIdx) return TaCompact.EMPTY;

        double[] out = new double[endIdx - startIdx + 1];
        double periodTotal = 0;
        int trailingIdx = startIdx - lookback;
        int i = trailingIdx;
        while (i < startIdx) periodTotal += in[i++];
        int outIdx = 0;
        do {
            periodTotal += in[i++];
            double tempReal = periodTotal;
            periodTotal -= in[trailingIdx++];
            out[outIdx++] = tempReal / period;
        } while (i <= endIdx);
        return new TaCompact(startIdx, out);
    }

    static double[] SMA(double[] real, int timeperiod) {
        TaUtil.requirePeriod(timeperiod, 2, 100000);
        return smaCompact(real, 0, real.length - 1, timeperiod).expand(real.length);
    }

    // ------------------------------------------------------------ EMA

    /** TA-Lib {@code TA_INT_EMA}. 첫 값은 앞 {@code period} 개의 SMA 로 시드한다. */
    static TaCompact emaCompact(double[] in, int startIdx, int endIdx, int period, double k) {
        int lookback = period - 1;
        if (startIdx < lookback) startIdx = lookback;
        if (startIdx > endIdx) return TaCompact.EMPTY;

        int today = startIdx - lookback;
        double tempReal = 0.0;
        for (int i = period; i-- > 0; ) tempReal += in[today++];
        double prevMA = tempReal / period;

        while (today <= startIdx) {
            prevMA = ((in[today++] - prevMA) * k) + prevMA;
        }
        double[] out = new double[endIdx - startIdx + 1];
        out[0] = prevMA;
        int outIdx = 1;
        while (today <= endIdx) {
            prevMA = ((in[today++] - prevMA) * k) + prevMA;
            out[outIdx++] = prevMA;
        }
        return new TaCompact(startIdx, out);
    }

    static double[] EMA(double[] real, int timeperiod) {
        TaUtil.requirePeriod(timeperiod, 2, 100000);
        return emaCompact(real, 0, real.length - 1, timeperiod, perToK(timeperiod))
                .expand(real.length);
    }

    // ------------------------------------------------------------ WMA

    static TaCompact wmaCompact(double[] in, int startIdx, int endIdx, int period) {
        int lookback = period - 1;
        if (startIdx < lookback) startIdx = lookback;
        if (startIdx > endIdx) return TaCompact.EMPTY;

        double[] out = new double[endIdx - startIdx + 1];
        if (period == 1) {
            int j = 0;
            for (int i = startIdx; i <= endIdx; i++) out[j++] = in[i];
            return new TaCompact(startIdx, out);
        }
        int divider = (period * (period + 1)) >> 1;
        int outIdx = 0;
        int trailingIdx = startIdx - lookback;

        double periodSum = 0, periodSub = 0;
        int inIdx = trailingIdx;
        int i = 1;
        while (inIdx < startIdx) {
            double tempReal = in[inIdx++];
            periodSub += tempReal;
            periodSum += tempReal * i;
            i++;
        }
        double trailingValue = 0.0;
        while (inIdx <= endIdx) {
            double tempReal = in[inIdx++];
            periodSub += tempReal;
            periodSum += tempReal * period;
            periodSub -= trailingValue;
            out[outIdx++] = periodSum / divider;
            periodSum -= periodSub;
            trailingValue = in[trailingIdx++];
        }
        return new TaCompact(startIdx, out);
    }

    static double[] WMA(double[] real, int timeperiod) {
        TaUtil.requirePeriod(timeperiod, 2, 100000);
        return wmaCompact(real, 0, real.length - 1, timeperiod).expand(real.length);
    }

    // ------------------------------------------------------------ DEMA / TEMA

    static double[] DEMA(double[] real, int timeperiod) {
        TaUtil.requirePeriod(timeperiod, 2, 100000);
        int n = real.length;
        int lookbackEMA = timeperiod - 1;
        int lookbackTotal = lookbackEMA * 2;
        if (TaUtil.start(n, lookbackTotal) < 0) return TaUtil.nan(n);

        double k = perToK(timeperiod);
        TaCompact first = emaCompact(real, lookbackTotal - lookbackEMA, n - 1, timeperiod, k);
        TaCompact second = emaCompact(first.values(), 0, first.size() - 1, timeperiod, k);

        double[] out = new double[second.size()];
        int firstIdx = second.begIdx();
        for (int i = 0; i < second.size(); i++) {
            out[i] = (2.0 * first.values()[firstIdx++]) - second.values()[i];
        }
        return new TaCompact(lookbackTotal, out).expand(n);
    }

    static double[] TEMA(double[] real, int timeperiod) {
        TaUtil.requirePeriod(timeperiod, 2, 100000);
        int n = real.length;
        int lookbackEMA = timeperiod - 1;
        int lookbackTotal = lookbackEMA * 3;
        if (TaUtil.start(n, lookbackTotal) < 0) return TaUtil.nan(n);

        double k = perToK(timeperiod);
        TaCompact first = emaCompact(real, lookbackTotal - lookbackEMA * 2, n - 1, timeperiod, k);
        TaCompact second = emaCompact(first.values(), 0, first.size() - 1, timeperiod, k);
        TaCompact third = emaCompact(second.values(), 0, second.size() - 1, timeperiod, k);

        double[] out = new double[third.size()];
        int secondIdx = third.begIdx();
        int firstIdx = third.begIdx() + second.begIdx();
        for (int i = 0; i < third.size(); i++) {
            out[i] = third.values()[i]
                    + ((3.0 * first.values()[firstIdx++]) - (3.0 * second.values()[secondIdx++]));
        }
        return new TaCompact(lookbackTotal, out).expand(n);
    }

    // ------------------------------------------------------------ TRIMA

    static TaCompact trimaCompact(double[] in, int startIdx, int endIdx, int period) {
        int lookbackTotal = period - 1;
        if (startIdx < lookbackTotal) startIdx = lookbackTotal;
        if (startIdx > endIdx) return TaCompact.EMPTY;

        double[] out = new double[endIdx - startIdx + 1];
        int outIdx = 0;
        double numerator, numeratorSub, numeratorAdd, factor, tempReal;
        int i, todayIdx, trailingIdx, middleIdx;

        if ((period % 2) == 1) {
            i = period >> 1;
            factor = 1.0 / ((double) (i + 1) * (i + 1));
            trailingIdx = startIdx - lookbackTotal;
            middleIdx = trailingIdx + i;
            todayIdx = middleIdx + i;
            numerator = 0.0;
            numeratorSub = 0.0;
            for (i = middleIdx; i >= trailingIdx; i--) {
                tempReal = in[i];
                numeratorSub += tempReal;
                numerator += numeratorSub;
            }
            numeratorAdd = 0.0;
            middleIdx++;
            for (i = middleIdx; i <= todayIdx; i++) {
                tempReal = in[i];
                numeratorAdd += tempReal;
                numerator += numeratorAdd;
            }
            tempReal = in[trailingIdx++];
            out[outIdx++] = numerator * factor;
            todayIdx++;
            while (todayIdx <= endIdx) {
                numerator -= numeratorSub;
                numeratorSub -= tempReal;
                tempReal = in[middleIdx++];
                numeratorSub += tempReal;
                numerator += numeratorAdd;
                numeratorAdd -= tempReal;
                tempReal = in[todayIdx++];
                numeratorAdd += tempReal;
                numerator += tempReal;
                tempReal = in[trailingIdx++];
                out[outIdx++] = numerator * factor;
            }
        } else {
            i = period >> 1;
            factor = 1.0 / ((double) i * (i + 1));
            trailingIdx = startIdx - lookbackTotal;
            middleIdx = trailingIdx + i - 1;
            todayIdx = middleIdx + i;
            numerator = 0.0;
            numeratorSub = 0.0;
            for (i = middleIdx; i >= trailingIdx; i--) {
                tempReal = in[i];
                numeratorSub += tempReal;
                numerator += numeratorSub;
            }
            numeratorAdd = 0.0;
            middleIdx++;
            for (i = middleIdx; i <= todayIdx; i++) {
                tempReal = in[i];
                numeratorAdd += tempReal;
                numerator += numeratorAdd;
            }
            tempReal = in[trailingIdx++];
            out[outIdx++] = numerator * factor;
            todayIdx++;
            while (todayIdx <= endIdx) {
                numerator -= numeratorSub;
                numeratorSub -= tempReal;
                tempReal = in[middleIdx++];
                numeratorSub += tempReal;
                numeratorAdd -= tempReal;
                numerator += numeratorAdd;
                tempReal = in[todayIdx++];
                numeratorAdd += tempReal;
                numerator += tempReal;
                tempReal = in[trailingIdx++];
                out[outIdx++] = numerator * factor;
            }
        }
        return new TaCompact(startIdx, out);
    }

    static double[] TRIMA(double[] real, int timeperiod) {
        TaUtil.requirePeriod(timeperiod, 2, 100000);
        return trimaCompact(real, 0, real.length - 1, timeperiod).expand(real.length);
    }

    // ------------------------------------------------------------ KAMA

    static TaCompact kamaCompact(double[] in, int startIdx, int endIdx, int period) {
        final double constMax = 2.0 / (30.0 + 1.0);
        final double constDiff = 2.0 / (2.0 + 1.0) - constMax;

        int lookbackTotal = period;
        if (startIdx < lookbackTotal) startIdx = lookbackTotal;
        if (startIdx > endIdx) return TaCompact.EMPTY;

        double sumROC1 = 0.0;
        int today = startIdx - lookbackTotal;
        int trailingIdx = today;
        for (int i = period; i-- > 0; ) {
            double t = in[today++];
            t -= in[today];
            sumROC1 += Math.abs(t);
        }
        double prevKAMA = in[today - 1];
        double tempReal = in[today];
        double tempReal2 = in[trailingIdx++];
        double periodROC = tempReal - tempReal2;
        double trailingValue = tempReal2;

        if ((sumROC1 <= periodROC) || TaUtil.isZero(sumROC1)) tempReal = 1.0;
        else tempReal = Math.abs(periodROC / sumROC1);
        tempReal = (tempReal * constDiff) + constMax;
        tempReal *= tempReal;
        prevKAMA = ((in[today++] - prevKAMA) * tempReal) + prevKAMA;

        while (today <= startIdx) {
            tempReal = in[today];
            tempReal2 = in[trailingIdx++];
            periodROC = tempReal - tempReal2;
            sumROC1 -= Math.abs(trailingValue - tempReal2);
            sumROC1 += Math.abs(tempReal - in[today - 1]);
            trailingValue = tempReal2;
            if ((sumROC1 <= periodROC) || TaUtil.isZero(sumROC1)) tempReal = 1.0;
            else tempReal = Math.abs(periodROC / sumROC1);
            tempReal = (tempReal * constDiff) + constMax;
            tempReal *= tempReal;
            prevKAMA = ((in[today++] - prevKAMA) * tempReal) + prevKAMA;
        }

        double[] out = new double[endIdx - startIdx + 1];
        out[0] = prevKAMA;
        int outIdx = 1;
        while (today <= endIdx) {
            tempReal = in[today];
            tempReal2 = in[trailingIdx++];
            periodROC = tempReal - tempReal2;
            sumROC1 -= Math.abs(trailingValue - tempReal2);
            sumROC1 += Math.abs(tempReal - in[today - 1]);
            trailingValue = tempReal2;
            if ((sumROC1 <= periodROC) || TaUtil.isZero(sumROC1)) tempReal = 1.0;
            else tempReal = Math.abs(periodROC / sumROC1);
            tempReal = (tempReal * constDiff) + constMax;
            tempReal *= tempReal;
            prevKAMA = ((in[today++] - prevKAMA) * tempReal) + prevKAMA;
            out[outIdx++] = prevKAMA;
        }
        return new TaCompact(startIdx, out);
    }

    static double[] KAMA(double[] real, int timeperiod) {
        TaUtil.requirePeriod(timeperiod, 2, 100000);
        return kamaCompact(real, 0, real.length - 1, timeperiod).expand(real.length);
    }

    // ------------------------------------------------------------ T3

    static TaCompact t3Compact(double[] in, int startIdx, int endIdx, int period, double vFactor) {
        int lookbackTotal = 6 * (period - 1);
        if (startIdx <= lookbackTotal) startIdx = lookbackTotal;
        if (startIdx > endIdx) return TaCompact.EMPTY;

        int today = startIdx - lookbackTotal;
        double k = 2.0 / (period + 1.0);
        double oneMinusK = 1.0 - k;

        double tempReal = in[today++];
        for (int i = period - 1; i > 0; i--) tempReal += in[today++];
        double e1 = tempReal / period;

        tempReal = e1;
        for (int i = period - 1; i > 0; i--) {
            e1 = (k * in[today++]) + (oneMinusK * e1);
            tempReal += e1;
        }
        double e2 = tempReal / period;

        tempReal = e2;
        for (int i = period - 1; i > 0; i--) {
            e1 = (k * in[today++]) + (oneMinusK * e1);
            e2 = (k * e1) + (oneMinusK * e2);
            tempReal += e2;
        }
        double e3 = tempReal / period;

        tempReal = e3;
        for (int i = period - 1; i > 0; i--) {
            e1 = (k * in[today++]) + (oneMinusK * e1);
            e2 = (k * e1) + (oneMinusK * e2);
            e3 = (k * e2) + (oneMinusK * e3);
            tempReal += e3;
        }
        double e4 = tempReal / period;

        tempReal = e4;
        for (int i = period - 1; i > 0; i--) {
            e1 = (k * in[today++]) + (oneMinusK * e1);
            e2 = (k * e1) + (oneMinusK * e2);
            e3 = (k * e2) + (oneMinusK * e3);
            e4 = (k * e3) + (oneMinusK * e4);
            tempReal += e4;
        }
        double e5 = tempReal / period;

        tempReal = e5;
        for (int i = period - 1; i > 0; i--) {
            e1 = (k * in[today++]) + (oneMinusK * e1);
            e2 = (k * e1) + (oneMinusK * e2);
            e3 = (k * e2) + (oneMinusK * e3);
            e4 = (k * e3) + (oneMinusK * e4);
            e5 = (k * e4) + (oneMinusK * e5);
            tempReal += e5;
        }
        double e6 = tempReal / period;

        while (today <= startIdx) {
            e1 = (k * in[today++]) + (oneMinusK * e1);
            e2 = (k * e1) + (oneMinusK * e2);
            e3 = (k * e2) + (oneMinusK * e3);
            e4 = (k * e3) + (oneMinusK * e4);
            e5 = (k * e4) + (oneMinusK * e5);
            e6 = (k * e5) + (oneMinusK * e6);
        }

        tempReal = vFactor * vFactor;
        double c1 = -(tempReal * vFactor);
        double c2 = 3.0 * (tempReal - c1);
        double c3 = -6.0 * tempReal - 3.0 * (vFactor - c1);
        double c4 = 1.0 + 3.0 * vFactor - c1 + 3.0 * tempReal;

        double[] out = new double[endIdx - startIdx + 1];
        int outIdx = 0;
        out[outIdx++] = c1 * e6 + c2 * e5 + c3 * e4 + c4 * e3;
        while (today <= endIdx) {
            e1 = (k * in[today++]) + (oneMinusK * e1);
            e2 = (k * e1) + (oneMinusK * e2);
            e3 = (k * e2) + (oneMinusK * e3);
            e4 = (k * e3) + (oneMinusK * e4);
            e5 = (k * e4) + (oneMinusK * e5);
            e6 = (k * e5) + (oneMinusK * e6);
            out[outIdx++] = c1 * e6 + c2 * e5 + c3 * e4 + c4 * e3;
        }
        return new TaCompact(startIdx, out);
    }

    static double[] T3(double[] real, int timeperiod, double vfactor) {
        TaUtil.requirePeriod(timeperiod, 2, 100000);
        return t3Compact(real, 0, real.length - 1, timeperiod, vfactor).expand(real.length);
    }

    // ------------------------------------------------------------ MA (디스패처)

    static TaCompact maCompact(double[] in, int startIdx, int endIdx, int period, int maType) {
        if (period == 1) {
            // TA-Lib: 기간 1이면 입력을 그대로 돌려준다.
            if (startIdx > endIdx) return TaCompact.EMPTY;
            double[] out = new double[endIdx - startIdx + 1];
            System.arraycopy(in, startIdx, out, 0, out.length);
            return new TaCompact(startIdx, out);
        }
        return switch (TaMaType.of(maType)) {
            case SMA -> smaCompact(in, startIdx, endIdx, period);
            case EMA -> emaCompact(in, startIdx, endIdx, period, perToK(period));
            case WMA -> wmaCompact(in, startIdx, endIdx, period);
            case DEMA -> sub(DEMA(sliceForChain(in), period), startIdx, endIdx, in.length);
            case TEMA -> sub(TEMA(sliceForChain(in), period), startIdx, endIdx, in.length);
            case TRIMA -> trimaCompact(in, startIdx, endIdx, period);
            case KAMA -> kamaCompact(in, startIdx, endIdx, period);
            case MAMA -> mamaForMa(in, startIdx, endIdx);
            case T3 -> t3Compact(in, startIdx, endIdx, period, 0.7);
        };
    }

    /** DEMA/TEMA 는 전체 배열 기준으로만 구현되어 있어 그대로 넘긴다. */
    private static double[] sliceForChain(double[] in) {
        return in;
    }

    /** 전체 길이 NaN 배열을 [startIdx, endIdx] 구간의 compact 로 되돌린다. */
    private static TaCompact sub(double[] full, int startIdx, int endIdx, int len) {
        int beg = startIdx;
        while (beg <= endIdx && Double.isNaN(full[beg])) beg++;
        if (beg > endIdx) return TaCompact.EMPTY;
        double[] out = new double[endIdx - beg + 1];
        System.arraycopy(full, beg, out, 0, out.length);
        return new TaCompact(beg, out);
    }

    /** MA(matype=MAMA) 는 TA-Lib 이 fastLimit=0.5, slowLimit=0.05 로 MAMA 를 부른다. */
    private static TaCompact mamaForMa(double[] in, int startIdx, int endIdx) {
        double[] mama = TaCycle.MAMA(in, 0.5, 0.05).mama();
        return sub(mama, startIdx, endIdx, in.length);
    }

    static double[] MA(double[] real, int timeperiod, int matype) {
        return maCompact(real, 0, real.length - 1, timeperiod, matype).expand(real.length);
    }

    // ------------------------------------------------------------ BBANDS

    static TaOut.Bands BBANDS(double[] real, int timeperiod, double nbdevup, double nbdevdn, int matype) {
        TaUtil.requirePeriod(timeperiod, 2, 100000);
        int n = real.length;
        TaCompact mid = maCompact(real, 0, n - 1, timeperiod, matype);
        if (mid.isEmpty()) {
            return new TaOut.Bands(TaUtil.nan(n), TaUtil.nan(n), TaUtil.nan(n));
        }
        int len = mid.size();
        double[] dev = new double[len];
        if (matype == TaMaType.SMA.code()) {
            TaStat.stddevUsingPrecalcMa(real, mid, timeperiod, dev);
        } else {
            TaCompact sd = TaStat.stddevCompact(real, mid.begIdx(), n - 1, timeperiod, 1.0);
            System.arraycopy(sd.values(), 0, dev, 0, Math.min(len, sd.size()));
        }
        double[] upper = new double[len];
        double[] lower = new double[len];
        for (int i = 0; i < len; i++) {
            double d = dev[i];
            double m = mid.values()[i];
            upper[i] = m + d * nbdevup;
            lower[i] = m - d * nbdevdn;
        }
        return new TaOut.Bands(
                new TaCompact(mid.begIdx(), upper).expand(n),
                mid.expand(n),
                new TaCompact(mid.begIdx(), lower).expand(n));
    }

    // ------------------------------------------------------------ ACCBANDS

    static TaOut.Bands ACCBANDS(double[] high, double[] low, double[] close, int timeperiod) {
        TaUtil.requireSameLength(high, low, close);
        TaUtil.requirePeriod(timeperiod, 2, 100000);
        int n = close.length;
        int lookback = timeperiod - 1;
        if (TaUtil.start(n, lookback) < 0) {
            return new TaOut.Bands(TaUtil.nan(n), TaUtil.nan(n), TaUtil.nan(n));
        }
        double[] t1 = new double[n];
        double[] t2 = new double[n];
        for (int i = 0; i < n; i++) {
            double tempReal = high[i] + low[i];
            if (!TaUtil.isZero(tempReal)) {
                tempReal = 4 * (high[i] - low[i]) / tempReal;
                t1[i] = high[i] * (1 + tempReal);
                t2[i] = low[i] * (1 - tempReal);
            } else {
                t1[i] = high[i];
                t2[i] = low[i];
            }
        }
        return new TaOut.Bands(
                smaCompact(t1, 0, n - 1, timeperiod).expand(n),
                smaCompact(close, 0, n - 1, timeperiod).expand(n),
                smaCompact(t2, 0, n - 1, timeperiod).expand(n));
    }

    // ------------------------------------------------------------ MIDPOINT / MIDPRICE

    static double[] MIDPOINT(double[] real, int timeperiod) {
        TaUtil.requirePeriod(timeperiod, 2, 100000);
        int n = real.length;
        int lookback = timeperiod - 1;
        double[] out = TaUtil.nan(n);
        int startIdx = TaUtil.start(n, lookback);
        if (startIdx < 0) return out;

        int today = startIdx;
        int trailingIdx = startIdx - lookback;
        while (today <= n - 1) {
            double lowest = real[trailingIdx];
            double highest = lowest;
            for (int i = trailingIdx + 1; i <= today; i++) {
                double tmp = real[i];
                if (tmp < lowest) lowest = tmp;
                else if (tmp > highest) highest = tmp;
            }
            out[today] = (highest + lowest) / 2.0;
            trailingIdx++;
            today++;
        }
        return out;
    }

    static double[] MIDPRICE(double[] high, double[] low, int timeperiod) {
        TaUtil.requireSameLength(high, low);
        TaUtil.requirePeriod(timeperiod, 2, 100000);
        int n = high.length;
        int lookback = timeperiod - 1;
        double[] out = TaUtil.nan(n);
        int startIdx = TaUtil.start(n, lookback);
        if (startIdx < 0) return out;

        int today = startIdx;
        int trailingIdx = startIdx - lookback;
        while (today <= n - 1) {
            double lowest = low[trailingIdx];
            double highest = high[trailingIdx];
            for (int i = trailingIdx + 1; i <= today; i++) {
                if (low[i] < lowest) lowest = low[i];
                if (high[i] > highest) highest = high[i];
            }
            out[today] = (highest + lowest) / 2.0;
            trailingIdx++;
            today++;
        }
        return out;
    }

    // ------------------------------------------------------------ SAR / SAREXT

    /** SAR 의 초기 방향 판정용. MINUS_DM(period=1) 의 첫 값과 같다. */
    private static boolean initialIsLong(double[] high, double[] low, int startIdx) {
        double diffM = low[startIdx - 1] - low[startIdx];
        double diffP = high[startIdx] - high[startIdx - 1];
        double epTemp = (diffM > 0 && diffP < diffM) ? diffM : 0.0;
        return !(epTemp > 0);
    }

    static double[] SAR(double[] high, double[] low, double acceleration, double maximum) {
        TaUtil.requireSameLength(high, low);
        int n = high.length;
        double[] out = TaUtil.nan(n);
        int startIdx = 1;
        if (startIdx > n - 1) return out;

        double af = acceleration;
        if (af > maximum) af = acceleration = maximum;

        boolean isLong = initialIsLong(high, low, startIdx);

        int todayIdx = startIdx;
        double newHigh = high[todayIdx - 1];
        double newLow = low[todayIdx - 1];
        double ep, sar;
        if (isLong) {
            ep = high[todayIdx];
            sar = newLow;
        } else {
            ep = low[todayIdx];
            sar = newHigh;
        }
        newLow = low[todayIdx];
        newHigh = high[todayIdx];

        int outIdx = startIdx;
        while (todayIdx <= n - 1) {
            double prevLow = newLow;
            double prevHigh = newHigh;
            newLow = low[todayIdx];
            newHigh = high[todayIdx];
            todayIdx++;

            if (isLong) {
                if (newLow <= sar) {
                    isLong = false;
                    sar = ep;
                    if (sar < prevHigh) sar = prevHigh;
                    if (sar < newHigh) sar = newHigh;
                    out[outIdx++] = sar;
                    af = acceleration;
                    ep = newLow;
                    sar = sar + af * (ep - sar);
                    if (sar < prevHigh) sar = prevHigh;
                    if (sar < newHigh) sar = newHigh;
                } else {
                    out[outIdx++] = sar;
                    if (newHigh > ep) {
                        ep = newHigh;
                        af += acceleration;
                        if (af > maximum) af = maximum;
                    }
                    sar = sar + af * (ep - sar);
                    if (sar > prevLow) sar = prevLow;
                    if (sar > newLow) sar = newLow;
                }
            } else {
                if (newHigh >= sar) {
                    isLong = true;
                    sar = ep;
                    if (sar > prevLow) sar = prevLow;
                    if (sar > newLow) sar = newLow;
                    out[outIdx++] = sar;
                    af = acceleration;
                    ep = newHigh;
                    sar = sar + af * (ep - sar);
                    if (sar > prevLow) sar = prevLow;
                    if (sar > newLow) sar = newLow;
                } else {
                    out[outIdx++] = sar;
                    if (newLow < ep) {
                        ep = newLow;
                        af += acceleration;
                        if (af > maximum) af = maximum;
                    }
                    sar = sar + af * (ep - sar);
                    if (sar < prevHigh) sar = prevHigh;
                    if (sar < newHigh) sar = newHigh;
                }
            }
        }
        return out;
    }

    static double[] SAREXT(double[] high, double[] low,
                           double startvalue, double offsetonreverse,
                           double accelerationinitlong, double accelerationlong, double accelerationmaxlong,
                           double accelerationinitshort, double accelerationshort, double accelerationmaxshort) {
        TaUtil.requireSameLength(high, low);
        int n = high.length;
        double[] out = TaUtil.nan(n);
        int startIdx = 1;
        if (startIdx > n - 1) return out;

        double afLong = accelerationinitlong;
        double afShort = accelerationinitshort;
        if (afLong > accelerationmaxlong) afLong = accelerationinitlong = accelerationmaxlong;
        if (accelerationlong > accelerationmaxlong) accelerationlong = accelerationmaxlong;
        if (afShort > accelerationmaxshort) afShort = accelerationinitshort = accelerationmaxshort;
        if (accelerationshort > accelerationmaxshort) accelerationshort = accelerationmaxshort;

        boolean isLong;
        if (startvalue == 0) isLong = initialIsLong(high, low, startIdx);
        else isLong = startvalue > 0;

        int todayIdx = startIdx;
        double newHigh = high[todayIdx - 1];
        double newLow = low[todayIdx - 1];
        double ep, sar;
        if (startvalue == 0) {
            if (isLong) {
                ep = high[todayIdx];
                sar = newLow;
            } else {
                ep = low[todayIdx];
                sar = newHigh;
            }
        } else if (startvalue > 0) {
            ep = high[todayIdx];
            sar = startvalue;
        } else {
            ep = low[todayIdx];
            sar = Math.abs(startvalue);
        }
        newLow = low[todayIdx];
        newHigh = high[todayIdx];

        int outIdx = startIdx;
        while (todayIdx <= n - 1) {
            double prevLow = newLow;
            double prevHigh = newHigh;
            newLow = low[todayIdx];
            newHigh = high[todayIdx];
            todayIdx++;

            if (isLong) {
                if (newLow <= sar) {
                    isLong = false;
                    sar = ep;
                    if (sar < prevHigh) sar = prevHigh;
                    if (sar < newHigh) sar = newHigh;
                    if (offsetonreverse != 0.0) sar += sar * offsetonreverse;
                    out[outIdx++] = -sar;
                    afShort = accelerationinitshort;
                    ep = newLow;
                    sar = sar + afShort * (ep - sar);
                    if (sar < prevHigh) sar = prevHigh;
                    if (sar < newHigh) sar = newHigh;
                } else {
                    out[outIdx++] = sar;
                    if (newHigh > ep) {
                        ep = newHigh;
                        afLong += accelerationlong;
                        if (afLong > accelerationmaxlong) afLong = accelerationmaxlong;
                    }
                    sar = sar + afLong * (ep - sar);
                    if (sar > prevLow) sar = prevLow;
                    if (sar > newLow) sar = newLow;
                }
            } else {
                if (newHigh >= sar) {
                    isLong = true;
                    sar = ep;
                    if (sar > prevLow) sar = prevLow;
                    if (sar > newLow) sar = newLow;
                    if (offsetonreverse != 0.0) sar -= sar * offsetonreverse;
                    out[outIdx++] = sar;
                    afLong = accelerationinitlong;
                    ep = newHigh;
                    sar = sar + afLong * (ep - sar);
                    if (sar > prevLow) sar = prevLow;
                    if (sar > newLow) sar = newLow;
                } else {
                    out[outIdx++] = -sar;
                    if (newLow < ep) {
                        ep = newLow;
                        afShort += accelerationshort;
                        if (afShort > accelerationmaxshort) afShort = accelerationmaxshort;
                    }
                    sar = sar + afShort * (ep - sar);
                    if (sar < prevHigh) sar = prevHigh;
                    if (sar < newHigh) sar = newHigh;
                }
            }
        }
        return out;
    }
}
