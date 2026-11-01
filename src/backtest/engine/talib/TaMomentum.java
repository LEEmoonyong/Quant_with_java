package backtest.engine.talib;

/**
 * Momentum Indicators.
 *
 * <p>TA-Lib 의 불안정 기간(unstable period)은 전부 기본값 0 으로 둔다. 파이썬에서
 * {@code talib.set_unstable_period()} 를 호출하면 값이 달라지므로 <b>호출하지 말 것</b>.
 */
final class TaMomentum {

    private TaMomentum() {
    }

    /** TA-Lib {@code TRUE_RANGE} 매크로 */
    private static double trueRange(double th, double tl, double yc) {
        double out = th - tl;
        double t = Math.abs(th - yc);
        if (t > out) out = t;
        t = Math.abs(tl - yc);
        if (t > out) out = t;
        return out;
    }

    // ------------------------------------------------------------ 방향성 지표(DM/DI/DX/ADX)

    static double[] MINUS_DM(double[] high, double[] low, int timeperiod) {
        return dmSeries(high, low, timeperiod, true);
    }

    static double[] PLUS_DM(double[] high, double[] low, int timeperiod) {
        return dmSeries(high, low, timeperiod, false);
    }

    private static double[] dmSeries(double[] high, double[] low, int period, boolean minus) {
        TaUtil.requireSameLength(high, low);
        TaUtil.requirePeriod(period, 1, 100000);
        int n = high.length;
        double[] out = TaUtil.nan(n);
        int lookbackTotal = period > 1 ? period - 1 : 1;
        int startIdx = TaUtil.start(n, lookbackTotal);
        if (startIdx < 0) return out;

        if (period <= 1) {
            int today = startIdx - 1;
            double prevHigh = high[today];
            double prevLow = low[today];
            int outIdx = startIdx;
            while (today < n - 1) {
                today++;
                double t = high[today];
                double diffP = t - prevHigh;
                prevHigh = t;
                t = low[today];
                double diffM = prevLow - t;
                prevLow = t;
                out[outIdx++] = pick(diffP, diffM, minus);
            }
            return out;
        }

        double prevDM = 0.0;
        int today = startIdx - lookbackTotal;
        double prevHigh = high[today];
        double prevLow = low[today];
        for (int i = period - 1; i-- > 0; ) {
            today++;
            double t = high[today];
            double diffP = t - prevHigh;
            prevHigh = t;
            t = low[today];
            double diffM = prevLow - t;
            prevLow = t;
            prevDM += pick(diffP, diffM, minus);
        }
        int outIdx = startIdx;
        out[outIdx++] = prevDM;
        while (today < n - 1) {
            today++;
            double t = high[today];
            double diffP = t - prevHigh;
            prevHigh = t;
            t = low[today];
            double diffM = prevLow - t;
            prevLow = t;
            prevDM = prevDM - (prevDM / period) + pick(diffP, diffM, minus);
            out[outIdx++] = prevDM;
        }
        return out;
    }

    private static double pick(double diffP, double diffM, boolean minus) {
        if (minus) return (diffM > 0 && diffP < diffM) ? diffM : 0.0;
        return (diffP > 0 && diffP > diffM) ? diffP : 0.0;
    }

    static double[] MINUS_DI(double[] high, double[] low, double[] close, int timeperiod) {
        return diSeries(high, low, close, timeperiod, true);
    }

    static double[] PLUS_DI(double[] high, double[] low, double[] close, int timeperiod) {
        return diSeries(high, low, close, timeperiod, false);
    }

    private static double[] diSeries(double[] high, double[] low, double[] close, int period, boolean minus) {
        TaUtil.requireSameLength(high, low, close);
        TaUtil.requirePeriod(period, 1, 100000);
        int n = high.length;
        double[] out = TaUtil.nan(n);
        int lookbackTotal = period > 1 ? period : 1;
        int startIdx = TaUtil.start(n, lookbackTotal);
        if (startIdx < 0) return out;

        if (period <= 1) {
            int today = startIdx - 1;
            double prevHigh = high[today], prevLow = low[today], prevClose = close[today];
            int outIdx = startIdx;
            while (today < n - 1) {
                today++;
                double t = high[today];
                double diffP = t - prevHigh;
                prevHigh = t;
                t = low[today];
                double diffM = prevLow - t;
                prevLow = t;
                double dm = pick(diffP, diffM, minus);
                if (dm > 0) {
                    double tr = trueRange(prevHigh, prevLow, prevClose);
                    out[outIdx++] = TaUtil.isZero(tr) ? 0.0 : dm / tr;
                } else {
                    out[outIdx++] = 0.0;
                }
                prevClose = close[today];
            }
            return out;
        }

        double prevDM = 0.0, prevTR = 0.0;
        int today = startIdx - lookbackTotal;
        double prevHigh = high[today], prevLow = low[today], prevClose = close[today];
        for (int i = period - 1; i-- > 0; ) {
            today++;
            double t = high[today];
            double diffP = t - prevHigh;
            prevHigh = t;
            t = low[today];
            double diffM = prevLow - t;
            prevLow = t;
            prevDM += pick(diffP, diffM, minus);
            prevTR += trueRange(prevHigh, prevLow, prevClose);
            prevClose = close[today];
        }
        // 불안정 기간 0 → 1회만 돈다.
        {
            today++;
            double t = high[today];
            double diffP = t - prevHigh;
            prevHigh = t;
            t = low[today];
            double diffM = prevLow - t;
            prevLow = t;
            prevDM = prevDM - (prevDM / period) + pick(diffP, diffM, minus);
            prevTR = prevTR - (prevTR / period) + trueRange(prevHigh, prevLow, prevClose);
            prevClose = close[today];
        }
        int outIdx = startIdx;
        out[outIdx++] = TaUtil.isZero(prevTR) ? 0.0 : 100.0 * (prevDM / prevTR);
        while (today < n - 1) {
            today++;
            double t = high[today];
            double diffP = t - prevHigh;
            prevHigh = t;
            t = low[today];
            double diffM = prevLow - t;
            prevLow = t;
            prevDM = prevDM - (prevDM / period) + pick(diffP, diffM, minus);
            prevTR = prevTR - (prevTR / period) + trueRange(prevHigh, prevLow, prevClose);
            prevClose = close[today];
            out[outIdx++] = TaUtil.isZero(prevTR) ? 0.0 : 100.0 * (prevDM / prevTR);
        }
        return out;
    }

    static double[] DX(double[] high, double[] low, double[] close, int timeperiod) {
        TaUtil.requireSameLength(high, low, close);
        TaUtil.requirePeriod(timeperiod, 1, 100000);
        int n = high.length;
        double[] out = TaUtil.nan(n);
        int period = timeperiod;
        int lookbackTotal = period > 1 ? period : 2;
        int startIdx = TaUtil.start(n, lookbackTotal);
        if (startIdx < 0) return out;

        double prevMinusDM = 0.0, prevPlusDM = 0.0, prevTR = 0.0;
        int today = startIdx - lookbackTotal;
        double prevHigh = high[today], prevLow = low[today], prevClose = close[today];
        for (int i = period - 1; i-- > 0; ) {
            today++;
            double t = high[today];
            double diffP = t - prevHigh;
            prevHigh = t;
            t = low[today];
            double diffM = prevLow - t;
            prevLow = t;
            if (diffM > 0 && diffP < diffM) prevMinusDM += diffM;
            else if (diffP > 0 && diffP > diffM) prevPlusDM += diffP;
            prevTR += trueRange(prevHigh, prevLow, prevClose);
            prevClose = close[today];
        }
        {
            today++;
            double t = high[today];
            double diffP = t - prevHigh;
            prevHigh = t;
            t = low[today];
            double diffM = prevLow - t;
            prevLow = t;
            prevMinusDM -= prevMinusDM / period;
            prevPlusDM -= prevPlusDM / period;
            if (diffM > 0 && diffP < diffM) prevMinusDM += diffM;
            else if (diffP > 0 && diffP > diffM) prevPlusDM += diffP;
            prevTR = prevTR - (prevTR / period) + trueRange(prevHigh, prevLow, prevClose);
            prevClose = close[today];
        }
        int outIdx = startIdx;
        out[outIdx] = dxValue(prevMinusDM, prevPlusDM, prevTR, 0.0);
        outIdx++;
        while (today < n - 1) {
            today++;
            double t = high[today];
            double diffP = t - prevHigh;
            prevHigh = t;
            t = low[today];
            double diffM = prevLow - t;
            prevLow = t;
            prevMinusDM -= prevMinusDM / period;
            prevPlusDM -= prevPlusDM / period;
            if (diffM > 0 && diffP < diffM) prevMinusDM += diffM;
            else if (diffP > 0 && diffP > diffM) prevPlusDM += diffP;
            prevTR = prevTR - (prevTR / period) + trueRange(prevHigh, prevLow, prevClose);
            prevClose = close[today];
            out[outIdx] = dxValue(prevMinusDM, prevPlusDM, prevTR, out[outIdx - 1]);
            outIdx++;
        }
        return out;
    }

    /** TR 이나 DI 합이 0 이면 TA-Lib 은 직전 값을 그대로 유지한다. */
    private static double dxValue(double minusDM, double plusDM, double tr, double prev) {
        if (TaUtil.isZero(tr)) return prev;
        double minusDI = 100.0 * (minusDM / tr);
        double plusDI = 100.0 * (plusDM / tr);
        double sum = minusDI + plusDI;
        if (TaUtil.isZero(sum)) return prev;
        return 100.0 * (Math.abs(minusDI - plusDI) / sum);
    }

    static double[] ADX(double[] high, double[] low, double[] close, int timeperiod) {
        TaUtil.requireSameLength(high, low, close);
        TaUtil.requirePeriod(timeperiod, 2, 100000);
        int n = high.length;
        double[] out = TaUtil.nan(n);
        int period = timeperiod;
        int lookbackTotal = (2 * period) - 1;
        int startIdx = TaUtil.start(n, lookbackTotal);
        if (startIdx < 0) return out;

        double prevMinusDM = 0.0, prevPlusDM = 0.0, prevTR = 0.0;
        int today = startIdx - lookbackTotal;
        double prevHigh = high[today], prevLow = low[today], prevClose = close[today];
        for (int i = period - 1; i-- > 0; ) {
            today++;
            double t = high[today];
            double diffP = t - prevHigh;
            prevHigh = t;
            t = low[today];
            double diffM = prevLow - t;
            prevLow = t;
            if (diffM > 0 && diffP < diffM) prevMinusDM += diffM;
            else if (diffP > 0 && diffP > diffM) prevPlusDM += diffP;
            prevTR += trueRange(prevHigh, prevLow, prevClose);
            prevClose = close[today];
        }
        double sumDX = 0.0;
        for (int i = period; i-- > 0; ) {
            today++;
            double t = high[today];
            double diffP = t - prevHigh;
            prevHigh = t;
            t = low[today];
            double diffM = prevLow - t;
            prevLow = t;
            prevMinusDM -= prevMinusDM / period;
            prevPlusDM -= prevPlusDM / period;
            if (diffM > 0 && diffP < diffM) prevMinusDM += diffM;
            else if (diffP > 0 && diffP > diffM) prevPlusDM += diffP;
            prevTR = prevTR - (prevTR / period) + trueRange(prevHigh, prevLow, prevClose);
            prevClose = close[today];
            if (!TaUtil.isZero(prevTR)) {
                double minusDI = 100.0 * (prevMinusDM / prevTR);
                double plusDI = 100.0 * (prevPlusDM / prevTR);
                double sum = minusDI + plusDI;
                if (!TaUtil.isZero(sum)) {
                    sumDX += 100.0 * (Math.abs(minusDI - plusDI) / sum);
                }
            }
        }
        double prevADX = sumDX / period;

        int outIdx = startIdx;
        out[outIdx++] = prevADX;
        while (today < n - 1) {
            today++;
            double t = high[today];
            double diffP = t - prevHigh;
            prevHigh = t;
            t = low[today];
            double diffM = prevLow - t;
            prevLow = t;
            prevMinusDM -= prevMinusDM / period;
            prevPlusDM -= prevPlusDM / period;
            if (diffM > 0 && diffP < diffM) prevMinusDM += diffM;
            else if (diffP > 0 && diffP > diffM) prevPlusDM += diffP;
            prevTR = prevTR - (prevTR / period) + trueRange(prevHigh, prevLow, prevClose);
            prevClose = close[today];
            if (!TaUtil.isZero(prevTR)) {
                double minusDI = 100.0 * (prevMinusDM / prevTR);
                double plusDI = 100.0 * (prevPlusDM / prevTR);
                double sum = minusDI + plusDI;
                if (!TaUtil.isZero(sum)) {
                    double dx = 100.0 * (Math.abs(minusDI - plusDI) / sum);
                    prevADX = ((prevADX * (period - 1)) + dx) / period;
                }
            }
            out[outIdx++] = prevADX;
        }
        return out;
    }

    static double[] ADXR(double[] high, double[] low, double[] close, int timeperiod) {
        TaUtil.requirePeriod(timeperiod, 2, 100000);
        int n = high.length;
        double[] out = TaUtil.nan(n);
        int adxrLookback = (2 * timeperiod) - 1 + (timeperiod - 1);
        int startIdx = TaUtil.start(n, adxrLookback);
        if (startIdx < 0) return out;

        double[] adx = ADX(high, low, close, timeperiod);
        int i = startIdx - (timeperiod - 1) + (timeperiod - 1); // adx[i] : 현재
        int j = startIdx - (timeperiod - 1);                    // adx[j] : timeperiod-1 봉 전
        for (int outIdx = startIdx; outIdx <= n - 1; outIdx++) {
            out[outIdx] = (adx[i++] + adx[j++]) / 2.0;
        }
        return out;
    }

    // ------------------------------------------------------------ RSI / CMO

    /** RSI 와 CMO 는 Wilder 평활 골격이 같고 마지막 식만 다르다. */
    private static double[] wilderGainLoss(double[] real, int period, boolean cmo) {
        TaUtil.requirePeriod(period, 2, 100000);
        int n = real.length;
        double[] out = TaUtil.nan(n);
        int lookbackTotal = period;
        int startIdx = TaUtil.start(n, lookbackTotal);
        if (startIdx < 0) return out;

        int today = startIdx - lookbackTotal;
        double prevValue = real[today];
        double prevGain = 0.0, prevLoss = 0.0;
        today++;
        for (int i = period; i > 0; i--) {
            double v = real[today++];
            double d = v - prevValue;
            prevValue = v;
            if (d < 0) prevLoss -= d;
            else prevGain += d;
        }
        prevLoss /= period;
        prevGain /= period;

        int outIdx = startIdx;
        if (today > startIdx) {
            out[outIdx++] = combine(prevGain, prevLoss, cmo);
        } else {
            while (today < startIdx) {
                double v = real[today];
                double d = v - prevValue;
                prevValue = v;
                prevLoss *= (period - 1);
                prevGain *= (period - 1);
                if (d < 0) prevLoss -= d;
                else prevGain += d;
                prevLoss /= period;
                prevGain /= period;
                today++;
            }
        }
        while (today <= n - 1) {
            double v = real[today++];
            double d = v - prevValue;
            prevValue = v;
            prevLoss *= (period - 1);
            prevGain *= (period - 1);
            if (d < 0) prevLoss -= d;
            else prevGain += d;
            prevLoss /= period;
            prevGain /= period;
            out[outIdx++] = combine(prevGain, prevLoss, cmo);
        }
        return out;
    }

    private static double combine(double gain, double loss, boolean cmo) {
        double sum = gain + loss;
        if (TaUtil.isZero(sum)) return 0.0;
        return cmo ? 100.0 * ((gain - loss) / sum) : 100.0 * (gain / sum);
    }

    static double[] RSI(double[] real, int timeperiod) {
        return wilderGainLoss(real, timeperiod, false);
    }

    static double[] CMO(double[] real, int timeperiod) {
        return wilderGainLoss(real, timeperiod, true);
    }

    // ------------------------------------------------------------ MOM / ROC 계열

    static double[] MOM(double[] real, int timeperiod) {
        return shift(real, timeperiod, (curr, prev) -> curr - prev);
    }

    static double[] ROC(double[] real, int timeperiod) {
        return shift(real, timeperiod, (curr, prev) -> prev != 0.0 ? ((curr / prev) - 1.0) * 100.0 : 0.0);
    }

    static double[] ROCP(double[] real, int timeperiod) {
        return shift(real, timeperiod, (curr, prev) -> prev != 0.0 ? (curr - prev) / prev : 0.0);
    }

    static double[] ROCR(double[] real, int timeperiod) {
        return shift(real, timeperiod, (curr, prev) -> prev != 0.0 ? curr / prev : 0.0);
    }

    static double[] ROCR100(double[] real, int timeperiod) {
        return shift(real, timeperiod, (curr, prev) -> prev != 0.0 ? (curr / prev) * 100.0 : 0.0);
    }

    private interface Shifted {
        double apply(double curr, double prev);
    }

    private static double[] shift(double[] real, int period, Shifted f) {
        TaUtil.requirePeriod(period, 1, 100000);
        int n = real.length;
        double[] out = TaUtil.nan(n);
        int startIdx = TaUtil.start(n, period);
        if (startIdx < 0) return out;
        int trailingIdx = startIdx - period;
        for (int today = startIdx; today <= n - 1; today++) {
            out[today] = f.apply(real[today], real[trailingIdx++]);
        }
        return out;
    }

    // ------------------------------------------------------------ WILLR

    static double[] WILLR(double[] high, double[] low, double[] close, int timeperiod) {
        TaUtil.requireSameLength(high, low, close);
        TaUtil.requirePeriod(timeperiod, 2, 100000);
        int n = high.length;
        double[] out = TaUtil.nan(n);
        int nbInitial = timeperiod - 1;
        int startIdx = TaUtil.start(n, nbInitial);
        if (startIdx < 0) return out;

        int outIdx = startIdx;
        int today = startIdx;
        int trailingIdx = startIdx - nbInitial;
        int lowestIdx = -1, highestIdx = -1;
        double diff = 0, highest = 0, lowest = 0;

        while (today <= n - 1) {
            double tmp = low[today];
            if (lowestIdx < trailingIdx) {
                lowestIdx = trailingIdx;
                lowest = low[lowestIdx];
                int i = lowestIdx;
                while (++i <= today) {
                    tmp = low[i];
                    if (tmp < lowest) {
                        lowestIdx = i;
                        lowest = tmp;
                    }
                }
                diff = (highest - lowest) / (-100.0);
            } else if (tmp <= lowest) {
                lowestIdx = today;
                lowest = tmp;
                diff = (highest - lowest) / (-100.0);
            }
            tmp = high[today];
            if (highestIdx < trailingIdx) {
                highestIdx = trailingIdx;
                highest = high[highestIdx];
                int i = highestIdx;
                while (++i <= today) {
                    tmp = high[i];
                    if (tmp > highest) {
                        highestIdx = i;
                        highest = tmp;
                    }
                }
                diff = (highest - lowest) / (-100.0);
            } else if (tmp >= highest) {
                highestIdx = today;
                highest = tmp;
                diff = (highest - lowest) / (-100.0);
            }
            out[outIdx++] = diff != 0.0 ? (highest - close[today]) / diff : 0.0;
            trailingIdx++;
            today++;
        }
        return out;
    }

    // ------------------------------------------------------------ AROON

    static TaOut.Aroon AROON(double[] high, double[] low, int timeperiod) {
        TaUtil.requireSameLength(high, low);
        TaUtil.requirePeriod(timeperiod, 2, 100000);
        int n = high.length;
        double[] up = TaUtil.nan(n);
        double[] down = TaUtil.nan(n);
        int startIdx = TaUtil.start(n, timeperiod);
        if (startIdx < 0) return new TaOut.Aroon(down, up);

        int today = startIdx;
        int trailingIdx = startIdx - timeperiod;
        int lowestIdx = -1, highestIdx = -1;
        double lowest = 0.0, highest = 0.0;
        double factor = 100.0 / timeperiod;

        while (today <= n - 1) {
            double tmp = low[today];
            if (lowestIdx < trailingIdx) {
                lowestIdx = trailingIdx;
                lowest = low[lowestIdx];
                int i = lowestIdx;
                while (++i <= today) {
                    tmp = low[i];
                    if (tmp <= lowest) {
                        lowestIdx = i;
                        lowest = tmp;
                    }
                }
            } else if (tmp <= lowest) {
                lowestIdx = today;
                lowest = tmp;
            }
            tmp = high[today];
            if (highestIdx < trailingIdx) {
                highestIdx = trailingIdx;
                highest = high[highestIdx];
                int i = highestIdx;
                while (++i <= today) {
                    tmp = high[i];
                    if (tmp >= highest) {
                        highestIdx = i;
                        highest = tmp;
                    }
                }
            } else if (tmp >= highest) {
                highestIdx = today;
                highest = tmp;
            }
            up[today] = factor * (timeperiod - (today - highestIdx));
            down[today] = factor * (timeperiod - (today - lowestIdx));
            trailingIdx++;
            today++;
        }
        return new TaOut.Aroon(down, up);
    }

    static double[] AROONOSC(double[] high, double[] low, int timeperiod) {
        TaUtil.requireSameLength(high, low);
        TaUtil.requirePeriod(timeperiod, 2, 100000);
        int n = high.length;
        double[] out = TaUtil.nan(n);
        int startIdx = TaUtil.start(n, timeperiod);
        if (startIdx < 0) return out;

        int today = startIdx;
        int trailingIdx = startIdx - timeperiod;
        int lowestIdx = -1, highestIdx = -1;
        double lowest = 0.0, highest = 0.0;
        double factor = 100.0 / timeperiod;

        while (today <= n - 1) {
            double tmp = low[today];
            if (lowestIdx < trailingIdx) {
                lowestIdx = trailingIdx;
                lowest = low[lowestIdx];
                int i = lowestIdx;
                while (++i <= today) {
                    tmp = low[i];
                    if (tmp <= lowest) {
                        lowestIdx = i;
                        lowest = tmp;
                    }
                }
            } else if (tmp <= lowest) {
                lowestIdx = today;
                lowest = tmp;
            }
            tmp = high[today];
            if (highestIdx < trailingIdx) {
                highestIdx = trailingIdx;
                highest = high[highestIdx];
                int i = highestIdx;
                while (++i <= today) {
                    tmp = high[i];
                    if (tmp >= highest) {
                        highestIdx = i;
                        highest = tmp;
                    }
                }
            } else if (tmp >= highest) {
                highestIdx = today;
                highest = tmp;
            }
            out[today] = factor * (highestIdx - lowestIdx);
            trailingIdx++;
            today++;
        }
        return out;
    }

    // ------------------------------------------------------------ BOP / CCI / IMI

    static double[] BOP(double[] open, double[] high, double[] low, double[] close) {
        TaUtil.requireSameLength(open, high, low, close);
        int n = open.length;
        double[] out = TaUtil.nan(n);
        for (int i = 0; i < n; i++) {
            double range = high[i] - low[i];
            out[i] = range < 0.00000001 ? 0.0 : (close[i] - open[i]) / range;
        }
        return out;
    }

    static double[] CCI(double[] high, double[] low, double[] close, int timeperiod) {
        TaUtil.requireSameLength(high, low, close);
        TaUtil.requirePeriod(timeperiod, 2, 100000);
        int n = high.length;
        double[] out = TaUtil.nan(n);
        int lookbackTotal = timeperiod - 1;
        int startIdx = TaUtil.start(n, lookbackTotal);
        if (startIdx < 0) return out;

        double[] circBuffer = new double[timeperiod];
        int circIdx = 0;
        int i = startIdx - lookbackTotal;
        if (timeperiod > 1) {
            while (i < startIdx) {
                circBuffer[circIdx] = (high[i] + low[i] + close[i]) / 3;
                i++;
                if (++circIdx == timeperiod) circIdx = 0;
            }
        }
        int outIdx = startIdx;
        do {
            double lastValue = (high[i] + low[i] + close[i]) / 3;
            circBuffer[circIdx] = lastValue;
            double theAverage = 0;
            for (int j = 0; j < timeperiod; j++) theAverage += circBuffer[j];
            theAverage /= timeperiod;
            double tempReal2 = 0;
            for (int j = 0; j < timeperiod; j++) tempReal2 += Math.abs(circBuffer[j] - theAverage);
            double tempReal = lastValue - theAverage;
            out[outIdx++] = (tempReal != 0.0 && tempReal2 != 0.0)
                    ? tempReal / (0.015 * (tempReal2 / timeperiod))
                    : 0.0;
            if (++circIdx == timeperiod) circIdx = 0;
            i++;
        } while (i <= n - 1);
        return out;
    }

    static double[] IMI(double[] open, double[] close, int timeperiod) {
        TaUtil.requireSameLength(open, close);
        TaUtil.requirePeriod(timeperiod, 2, 100000);
        int n = open.length;
        double[] out = TaUtil.nan(n);
        int lookback = timeperiod - 1;
        int startIdx = TaUtil.start(n, lookback);
        if (startIdx < 0) return out;

        for (int today = startIdx; today <= n - 1; today++) {
            double upsum = 0.0, downsum = 0.0;
            for (int i = today - lookback; i <= today; i++) {
                if (close[i] > open[i]) upsum += (close[i] - open[i]);
                else downsum += (open[i] - close[i]);
            }
            out[today] = 100.0 * (upsum / (upsum + downsum));
        }
        return out;
    }

    // ------------------------------------------------------------ MFI

    static double[] MFI(double[] high, double[] low, double[] close, double[] volume, int timeperiod) {
        TaUtil.requireSameLength(high, low, close, volume);
        TaUtil.requirePeriod(timeperiod, 2, 100000);
        int n = high.length;
        double[] out = TaUtil.nan(n);
        int lookbackTotal = timeperiod;
        int startIdx = TaUtil.start(n, lookbackTotal);
        if (startIdx < 0) return out;

        double[] pos = new double[timeperiod];
        double[] neg = new double[timeperiod];
        int circIdx = 0;

        int today = startIdx - lookbackTotal;
        double prevValue = (high[today] + low[today] + close[today]) / 3.0;
        double posSumMF = 0.0, negSumMF = 0.0;
        today++;
        for (int i = timeperiod; i > 0; i--) {
            double tv1 = (high[today] + low[today] + close[today]) / 3.0;
            double tv2 = tv1 - prevValue;
            prevValue = tv1;
            tv1 *= volume[today++];
            if (tv2 < 0) {
                neg[circIdx] = tv1;
                negSumMF += tv1;
                pos[circIdx] = 0.0;
            } else if (tv2 > 0) {
                pos[circIdx] = tv1;
                posSumMF += tv1;
                neg[circIdx] = 0.0;
            } else {
                pos[circIdx] = 0.0;
                neg[circIdx] = 0.0;
            }
            if (++circIdx == timeperiod) circIdx = 0;
        }

        int outIdx = startIdx;
        if (today > startIdx) {
            double sum = posSumMF + negSumMF;
            out[outIdx++] = sum < 1.0 ? 0.0 : 100.0 * (posSumMF / sum);
        }
        while (today <= n - 1) {
            posSumMF -= pos[circIdx];
            negSumMF -= neg[circIdx];
            double tv1 = (high[today] + low[today] + close[today]) / 3.0;
            double tv2 = tv1 - prevValue;
            prevValue = tv1;
            tv1 *= volume[today++];
            if (tv2 < 0) {
                neg[circIdx] = tv1;
                negSumMF += tv1;
                pos[circIdx] = 0.0;
            } else if (tv2 > 0) {
                pos[circIdx] = tv1;
                posSumMF += tv1;
                neg[circIdx] = 0.0;
            } else {
                pos[circIdx] = 0.0;
                neg[circIdx] = 0.0;
            }
            double sum = posSumMF + negSumMF;
            out[outIdx++] = sum < 1.0 ? 0.0 : 100.0 * (posSumMF / sum);
            if (++circIdx == timeperiod) circIdx = 0;
        }
        return out;
    }

    // ------------------------------------------------------------ ULTOSC

    static double[] ULTOSC(double[] high, double[] low, double[] close,
                           int timeperiod1, int timeperiod2, int timeperiod3) {
        TaUtil.requireSameLength(high, low, close);
        int n = high.length;
        double[] out = TaUtil.nan(n);

        // TA-Lib 은 인자로 준 순서를 무시하고 기간을 정렬해서 쓴다.
        // 가중치 4 가 붙는 p1 이 가장 짧은 기간이다 — 순서를 뒤집으면 값이 통째로 달라진다.
        int[] p = {timeperiod1, timeperiod2, timeperiod3};
        java.util.Arrays.sort(p);
        int p1 = p[0], p2 = p[1], p3 = p[2];

        int lookbackTotal = Math.max(p1, Math.max(p2, p3));
        int startIdx = TaUtil.start(n, lookbackTotal);
        if (startIdx < 0) return out;

        double[] a = new double[3];
        double[] b = new double[3];
        int[] periods = {p1, p2, p3};
        for (int k = 0; k < 3; k++) {
            a[k] = 0;
            b[k] = 0;
            for (int i = startIdx - periods[k] + 1; i < startIdx; i++) {
                a[k] += closeMinusTrueLow(high, low, close, i);
                b[k] += trueRangeAt(high, low, close, i);
            }
        }

        int today = startIdx;
        int outIdx = startIdx;
        int[] trailing = {today - p1 + 1, today - p2 + 1, today - p3 + 1};
        while (today <= n - 1) {
            double cmtl = closeMinusTrueLow(high, low, close, today);
            double tr = trueRangeAt(high, low, close, today);
            for (int k = 0; k < 3; k++) {
                a[k] += cmtl;
                b[k] += tr;
            }
            double output = 0.0;
            if (!TaUtil.isZero(b[0])) output += 4.0 * (a[0] / b[0]);
            if (!TaUtil.isZero(b[1])) output += 2.0 * (a[1] / b[1]);
            if (!TaUtil.isZero(b[2])) output += a[2] / b[2];
            for (int k = 0; k < 3; k++) {
                a[k] -= closeMinusTrueLow(high, low, close, trailing[k]);
                b[k] -= trueRangeAt(high, low, close, trailing[k]);
                trailing[k]++;
            }
            out[outIdx++] = 100.0 * (output / 7.0);
            today++;
        }
        return out;
    }

    private static double closeMinusTrueLow(double[] high, double[] low, double[] close, int day) {
        double trueLow = Math.min(low[day], close[day - 1]);
        return close[day] - trueLow;
    }

    private static double trueRangeAt(double[] high, double[] low, double[] close, int day) {
        return trueRange(high[day], low[day], close[day - 1]);
    }

    // ------------------------------------------------------------ APO / PPO

    private static double[] priceOscillator(double[] real, int fastperiod, int slowperiod,
                                            int matype, boolean percentage) {
        int n = real.length;
        if (slowperiod < fastperiod) {
            int t = slowperiod;
            slowperiod = fastperiod;
            fastperiod = t;
        }
        TaCompact fast = TaOverlap.maCompact(real, 0, n - 1, fastperiod, matype);
        TaCompact slow = TaOverlap.maCompact(real, 0, n - 1, slowperiod, matype);
        if (slow.isEmpty()) return TaUtil.nan(n);

        int beg = slow.begIdx();
        double[] res = new double[slow.size()];
        int j = beg - fast.begIdx();
        for (int i = 0; i < res.length; i++, j++) {
            double slowVal = slow.values()[i];
            double fastVal = fast.values()[j];
            if (percentage) {
                res[i] = TaUtil.isZero(slowVal) ? 0.0 : ((fastVal - slowVal) / slowVal) * 100.0;
            } else {
                res[i] = fastVal - slowVal;
            }
        }
        return new TaCompact(beg, res).expand(n);
    }

    static double[] APO(double[] real, int fastperiod, int slowperiod, int matype) {
        return priceOscillator(real, fastperiod, slowperiod, matype, false);
    }

    static double[] PPO(double[] real, int fastperiod, int slowperiod, int matype) {
        return priceOscillator(real, fastperiod, slowperiod, matype, true);
    }

    // ------------------------------------------------------------ MACD 3종

    /** TA-Lib {@code TA_INT_MACD}. fast/slow 를 0 으로 주면 12/26 고정 계수(MACDFIX)를 쓴다. */
    private static TaOut.Macd intMacd(double[] real, int fastperiod, int slowperiod, int signalperiod) {
        int n = real.length;
        if (slowperiod < fastperiod) {
            int t = slowperiod;
            slowperiod = fastperiod;
            fastperiod = t;
        }
        double k1, k2;
        if (slowperiod != 0) {
            k1 = TaOverlap.perToK(slowperiod);
        } else {
            slowperiod = 26;
            k1 = 0.075;
        }
        if (fastperiod != 0) {
            k2 = TaOverlap.perToK(fastperiod);
        } else {
            fastperiod = 12;
            k2 = 0.15;
        }
        int lookbackSignal = signalperiod - 1;
        int lookbackTotal = lookbackSignal + (slowperiod - 1);
        if (TaUtil.start(n, lookbackTotal) < 0) {
            return new TaOut.Macd(TaUtil.nan(n), TaUtil.nan(n), TaUtil.nan(n));
        }
        int startIdx = lookbackTotal;
        int from = startIdx - lookbackSignal;

        TaCompact slowEMA = TaOverlap.emaCompact(real, from, n - 1, slowperiod, k1);
        TaCompact fastEMA = TaOverlap.emaCompact(real, from, n - 1, fastperiod, k2);

        double[] diff = new double[slowEMA.size()];
        for (int i = 0; i < diff.length; i++) {
            diff[i] = fastEMA.values()[i] - slowEMA.values()[i];
        }
        double[] macd = new double[n - startIdx];
        System.arraycopy(diff, lookbackSignal, macd, 0, macd.length);

        TaCompact sig = TaOverlap.emaCompact(diff, 0, diff.length - 1, signalperiod,
                TaOverlap.perToK(signalperiod));
        double[] signal = sig.values();
        double[] hist = new double[macd.length];
        for (int i = 0; i < hist.length; i++) hist[i] = macd[i] - signal[i];

        return new TaOut.Macd(
                new TaCompact(startIdx, macd).expand(n),
                new TaCompact(startIdx, signal).expand(n),
                new TaCompact(startIdx, hist).expand(n));
    }

    static TaOut.Macd MACD(double[] real, int fastperiod, int slowperiod, int signalperiod) {
        return intMacd(real, fastperiod, slowperiod, signalperiod);
    }

    static TaOut.Macd MACDFIX(double[] real, int signalperiod) {
        return intMacd(real, 0, 0, signalperiod);
    }

    static TaOut.Macd MACDEXT(double[] real, int fastperiod, int fastmatype,
                              int slowperiod, int slowmatype,
                              int signalperiod, int signalmatype) {
        int n = real.length;
        if (slowperiod < fastperiod) {
            int t = slowperiod;
            slowperiod = fastperiod;
            fastperiod = t;
            int tm = slowmatype;
            slowmatype = fastmatype;
            fastmatype = tm;
        }
        int lookbackLargest = Math.max(maLookback(fastperiod, fastmatype), maLookback(slowperiod, slowmatype));
        int lookbackSignal = maLookback(signalperiod, signalmatype);
        int lookbackTotal = lookbackSignal + lookbackLargest;
        if (TaUtil.start(n, lookbackTotal) < 0) {
            return new TaOut.Macd(TaUtil.nan(n), TaUtil.nan(n), TaUtil.nan(n));
        }
        int startIdx = lookbackTotal;
        int from = startIdx - lookbackSignal;

        TaCompact slowMA = TaOverlap.maCompact(real, from, n - 1, slowperiod, slowmatype);
        TaCompact fastMA = TaOverlap.maCompact(real, from, n - 1, fastperiod, fastmatype);

        double[] diff = new double[slowMA.size()];
        for (int i = 0; i < diff.length; i++) {
            diff[i] = fastMA.values()[i] - slowMA.values()[i];
        }
        double[] macd = new double[n - startIdx];
        System.arraycopy(diff, lookbackSignal, macd, 0, macd.length);

        TaCompact sig = TaOverlap.maCompact(diff, 0, diff.length - 1, signalperiod, signalmatype);
        double[] signal = sig.values();
        double[] hist = new double[macd.length];
        for (int i = 0; i < hist.length; i++) hist[i] = macd[i] - signal[i];

        return new TaOut.Macd(
                new TaCompact(startIdx, macd).expand(n),
                new TaCompact(startIdx, signal).expand(n),
                new TaCompact(startIdx, hist).expand(n));
    }

    /** MA 종류별 lookback. STOCH/MACDEXT 처럼 MA 를 부품으로 쓰는 함수들이 필요로 한다. */
    static int maLookback(int period, int matype) {
        if (period <= 1) return 0;
        return switch (TaMaType.of(matype)) {
            case SMA, EMA, WMA, TRIMA -> period - 1;
            case DEMA -> (period - 1) * 2;
            case TEMA -> (period - 1) * 3;
            case KAMA -> period;
            case MAMA -> 32;
            case T3 -> 6 * (period - 1);
        };
    }

    // ------------------------------------------------------------ STOCH 계열

    /** fastK 를 compact 로 계산한다. STOCH/STOCHF 가 공유. */
    private static double[] fastK(double[] high, double[] low, double[] close,
                                  int fastkPeriod, int trailingStart, int endIdx) {
        int lookbackK = fastkPeriod - 1;
        int trailingIdx = trailingStart;
        int today = trailingIdx + lookbackK;
        int lowestIdx = -1, highestIdx = -1;
        double diff = 0, highest = 0, lowest = 0;
        double[] buf = new double[endIdx - today + 1];
        int outIdx = 0;

        while (today <= endIdx) {
            double tmp = low[today];
            if (lowestIdx < trailingIdx) {
                lowestIdx = trailingIdx;
                lowest = low[lowestIdx];
                int i = lowestIdx;
                while (++i <= today) {
                    tmp = low[i];
                    if (tmp < lowest) {
                        lowestIdx = i;
                        lowest = tmp;
                    }
                }
                diff = (highest - lowest) / 100.0;
            } else if (tmp <= lowest) {
                lowestIdx = today;
                lowest = tmp;
                diff = (highest - lowest) / 100.0;
            }
            tmp = high[today];
            if (highestIdx < trailingIdx) {
                highestIdx = trailingIdx;
                highest = high[highestIdx];
                int i = highestIdx;
                while (++i <= today) {
                    tmp = high[i];
                    if (tmp > highest) {
                        highestIdx = i;
                        highest = tmp;
                    }
                }
                diff = (highest - lowest) / 100.0;
            } else if (tmp >= highest) {
                highestIdx = today;
                highest = tmp;
                diff = (highest - lowest) / 100.0;
            }
            buf[outIdx++] = diff != 0.0 ? (close[today] - lowest) / diff : 0.0;
            trailingIdx++;
            today++;
        }
        return buf;
    }

    static TaOut.Stoch STOCH(double[] high, double[] low, double[] close,
                             int fastk_period, int slowk_period, int slowk_matype,
                             int slowd_period, int slowd_matype) {
        TaUtil.requireSameLength(high, low, close);
        int n = high.length;
        int lookbackK = fastk_period - 1;
        int lookbackKSlow = maLookback(slowk_period, slowk_matype);
        int lookbackDSlow = maLookback(slowd_period, slowd_matype);
        int lookbackTotal = lookbackK + lookbackDSlow + lookbackKSlow;
        if (TaUtil.start(n, lookbackTotal) < 0) {
            return new TaOut.Stoch(TaUtil.nan(n), TaUtil.nan(n));
        }
        int startIdx = lookbackTotal;
        double[] raw = fastK(high, low, close, fastk_period, startIdx - lookbackTotal, n - 1);

        TaCompact slowK = TaOverlap.maCompact(raw, 0, raw.length - 1, slowk_period, slowk_matype);
        TaCompact slowD = TaOverlap.maCompact(slowK.values(), 0, slowK.size() - 1, slowd_period, slowd_matype);

        double[] k = new double[slowD.size()];
        System.arraycopy(slowK.values(), lookbackDSlow, k, 0, k.length);
        return new TaOut.Stoch(
                new TaCompact(startIdx, k).expand(n),
                new TaCompact(startIdx, slowD.values()).expand(n));
    }

    static TaOut.StochF STOCHF(double[] high, double[] low, double[] close,
                               int fastk_period, int fastd_period, int fastd_matype) {
        TaUtil.requireSameLength(high, low, close);
        int n = high.length;
        int lookbackK = fastk_period - 1;
        int lookbackFastD = maLookback(fastd_period, fastd_matype);
        int lookbackTotal = lookbackK + lookbackFastD;
        if (TaUtil.start(n, lookbackTotal) < 0) {
            return new TaOut.StochF(TaUtil.nan(n), TaUtil.nan(n));
        }
        int startIdx = lookbackTotal;
        double[] raw = fastK(high, low, close, fastk_period, startIdx - lookbackTotal, n - 1);

        TaCompact fastD = TaOverlap.maCompact(raw, 0, raw.length - 1, fastd_period, fastd_matype);
        double[] k = new double[fastD.size()];
        System.arraycopy(raw, lookbackFastD, k, 0, k.length);
        return new TaOut.StochF(
                new TaCompact(startIdx, k).expand(n),
                new TaCompact(startIdx, fastD.values()).expand(n));
    }

    static TaOut.StochF STOCHRSI(double[] real, int timeperiod,
                                 int fastk_period, int fastd_period, int fastd_matype) {
        int n = real.length;
        int lookbackSTOCHF = (fastk_period - 1) + maLookback(fastd_period, fastd_matype);
        int lookbackTotal = timeperiod + lookbackSTOCHF;
        if (TaUtil.start(n, lookbackTotal) < 0) {
            return new TaOut.StochF(TaUtil.nan(n), TaUtil.nan(n));
        }
        int startIdx = lookbackTotal;
        double[] rsi = RSI(real, timeperiod);
        // RSI 의 유효 구간만 잘라 STOCHF 에 먹인다 (TA-Lib 의 tempRSIBuffer 와 같은 범위).
        int rsiFrom = startIdx - lookbackSTOCHF;
        int len = n - rsiFrom;
        double[] buf = new double[len];
        System.arraycopy(rsi, rsiFrom, buf, 0, len);

        TaOut.StochF sf = STOCHF(buf, buf, buf, fastk_period, fastd_period, fastd_matype);
        double[] k = TaUtil.nan(n);
        double[] d = TaUtil.nan(n);
        for (int i = 0; i < len; i++) {
            if (!Double.isNaN(sf.fastk()[i])) k[rsiFrom + i] = sf.fastk()[i];
            if (!Double.isNaN(sf.fastd()[i])) d[rsiFrom + i] = sf.fastd()[i];
        }
        return new TaOut.StochF(k, d);
    }

    // ------------------------------------------------------------ TRIX

    static double[] TRIX(double[] real, int timeperiod) {
        TaUtil.requirePeriod(timeperiod, 1, 100000);
        int n = real.length;
        int emaLookback = timeperiod - 1;
        int totalLookback = (emaLookback * 3) + 1; // ROCR(1) 의 lookback 은 1
        if (TaUtil.start(n, totalLookback) < 0) return TaUtil.nan(n);

        int startIdx = totalLookback;
        double k = TaOverlap.perToK(timeperiod);
        TaCompact e1 = TaOverlap.emaCompact(real, startIdx - totalLookback, n - 1, timeperiod, k);
        TaCompact e2 = TaOverlap.emaCompact(e1.values(), 0, e1.size() - 1, timeperiod, k);
        TaCompact e3 = TaOverlap.emaCompact(e2.values(), 0, e2.size() - 1, timeperiod, k);

        double[] src = e3.values();
        double[] out = new double[src.length - 1];
        for (int i = 0; i < out.length; i++) {
            double prev = src[i];
            out[i] = prev != 0.0 ? ((src[i + 1] / prev) - 1.0) * 100.0 : 0.0;
        }
        return new TaCompact(startIdx, out).expand(n);
    }
}
