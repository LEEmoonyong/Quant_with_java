package backtest.engine;

import java.util.List;

/**
 * 기술적 지표 계산 유틸리티.
 * 모든 전략에서 공통으로 사용한다.
 */
public final class Indicators {

    private Indicators() {
    }

    /**
     * 단순 이동평균 (SMA)
     */
    public static double sma(List<Bar> bars, int from, int toExclusive) {
        double sum = 0;
        int count = toExclusive - from;
        if (count <= 0) return 0;
        for (int i = from; i < toExclusive; i++) {
            sum += bars.get(i).close();
        }
        return sum / count;
    }

    /**
     * 지수 이동평균 (EMA)
     */
    public static double ema(List<Bar> bars, int from, int toExclusive, int period) {
        if (toExclusive - from < period) return 0;
        double multiplier = 2.0 / (period + 1);
        double ema = sma(bars, from, from + period);
        for (int i = from + period; i < toExclusive; i++) {
            ema = (bars.get(i).close() - ema) * multiplier + ema;
        }
        return ema;
    }

    /**
     * RSI (상대강도지수). 최근 period개 변화량만 사용 (롤링 윈도우).
     */
    public static double rsi(List<Bar> bars, int from, int toExclusive, int period) {
        int len = toExclusive - from;
        if (len < period + 1) return 50;

        int start = Math.max(from + 1, toExclusive - period);
        double gains = 0;
        double losses = 0;
        for (int i = start; i < toExclusive; i++) {
            double change = bars.get(i).close() - bars.get(i - 1).close();
            if (change > 0) gains += change;
            else losses += Math.abs(change);
        }
        double avgGain = gains / period;
        double avgLoss = losses / period;
        if (avgLoss == 0) return 100;
        double rs = avgGain / avgLoss;
        return 100 - (100 / (1 + rs));
    }

    /**
     * N 기간 고점 (highest high)
     */
    public static double highest(List<Bar> bars, int from, int toExclusive) {
        double h = Double.MIN_VALUE;
        for (int i = from; i < toExclusive; i++) {
            if (bars.get(i).high() > h) h = bars.get(i).high();
        }
        return h == Double.MIN_VALUE ? 0 : h;
    }

    /**
     * N 기간 저점 (lowest low)
     */
    public static double lowest(List<Bar> bars, int from, int toExclusive) {
        double l = Double.MAX_VALUE;
        for (int i = from; i < toExclusive; i++) {
            if (bars.get(i).low() < l) l = bars.get(i).low();
        }
        return l == Double.MAX_VALUE ? 0 : l;
    }

    /**
     * ATR (Average True Range). 변동성 측정.
     */
    public static double atr(List<Bar> bars, int from, int toExclusive, int period) {
        int len = toExclusive - from;
        if (len < period + 1) return 0;

        double sum = 0;
        for (int i = from + 1; i < Math.min(from + period + 1, toExclusive); i++) {
            double high = bars.get(i).high();
            double low = bars.get(i).low();
            double prevClose = bars.get(i - 1).close();
            double tr = Math.max(high - low, Math.max(Math.abs(high - prevClose), Math.abs(low - prevClose)));
            sum += tr;
        }
        return sum / period;
    }

    // ----- 전체 시리즈 (캐싱용) -----

    /** SMA 전체 시리즈. result[i] = sma(bars, max(0,i-period), i) = 기존 sma(bars,from,to)와 동일 의미 */
    public static double[] smaSeries(List<Bar> bars, int period) {
        int n = bars.size();
        double[] out = new double[n];
        for (int i = period; i < n; i++) {
            out[i] = sma(bars, i - period, i);
        }
        return out;
    }

    /** EMA 전체 시리즈. result[i] = ema(bars, 0, i+1, period) */
    public static double[] emaSeries(List<Bar> bars, int period) {
        int n = bars.size();
        double[] out = new double[n];
        if (n < period) return out;
        double k = 2.0 / (period + 1);
        double ema = sma(bars, 0, period);
        out[period - 1] = ema;
        for (int i = period; i < n; i++) {
            ema = (bars.get(i).close() - ema) * k + ema;
            out[i] = ema;
        }
        return out;
    }

    /** RSI 전체 시리즈. 보유 기간 미만 인덱스는 50 */
    public static double[] rsiSeries(List<Bar> bars, int period) {
        int n = bars.size();
        double[] out = new double[n];
        for (int i = 0; i < Math.min(period + 1, n); i++) out[i] = 50;
        for (int i = period + 1; i < n; i++) {
            out[i] = rsi(bars, 0, i + 1, period);
        }
        return out;
    }

    /** ATR 전체 시리즈 */
    public static double[] atrSeries(List<Bar> bars, int period) {
        int n = bars.size();
        double[] out = new double[n];
        for (int i = 0; i < Math.min(period, n); i++) out[i] = 0;
        for (int i = period; i < n; i++) {
            out[i] = atr(bars, Math.max(0, i - period), i + 1, period);
        }
        return out;
    }

    /** MACD 전체. macdLine[i], signalLine[i], histogram[i]. fast=12, slow=26, signal=9 */
    public static MacdResult macdSeries(List<Bar> bars, int fastPeriod, int slowPeriod, int signalPeriod) {
        int n = bars.size();
        double[] fast = emaSeries(bars, fastPeriod);
        double[] slow = emaSeries(bars, slowPeriod);
        double[] macdLine = new double[n];
        for (int i = 0; i < n; i++) macdLine[i] = fast[i] - slow[i];
        double[] signalLine = emaOfArray(macdLine, signalPeriod);
        double[] histogram = new double[n];
        for (int i = 0; i < n; i++) histogram[i] = macdLine[i] - signalLine[i];
        return new MacdResult(macdLine, signalLine, histogram);
    }

    private static double[] emaOfArray(double[] values, int period) {
        int n = values.length;
        double[] out = new double[n];
        if (n < period) return out;
        double k = 2.0 / (period + 1);
        double sum = 0;
        for (int i = 0; i < period; i++) sum += values[i];
        double ema = sum / period;
        for (int i = 0; i < period - 1; i++) out[i] = 0;
        out[period - 1] = ema;
        for (int i = period; i < n; i++) {
            ema = (values[i] - ema) * k + ema;
            out[i] = ema;
        }
        return out;
    }

    /** Bollinger Bands. period=20, stdDev=2.0 */
    public static BbResult bollingerSeries(List<Bar> bars, int period, double stdDevMultiplier) {
        int n = bars.size();
        double[] middle = smaSeries(bars, period);
        double[] upper = new double[n];
        double[] lower = new double[n];
        for (int i = period - 1; i < n; i++) {
            double mean = middle[i];
            double sumSq = 0;
            for (int j = i - period + 1; j <= i; j++) {
                double d = bars.get(j).close() - mean;
                sumSq += d * d;
            }
            double std = Math.sqrt(sumSq / period);
            upper[i] = mean + stdDevMultiplier * std;
            lower[i] = mean - stdDevMultiplier * std;
        }
        return new BbResult(upper, middle, lower);
    }

    /** Stochastic %K, %D. kPeriod=14, dPeriod=3 */
    public static StochResult stochSeries(List<Bar> bars, int kPeriod, int dPeriod) {
        int n = bars.size();
        double[] k = new double[n];
        for (int i = kPeriod - 1; i < n; i++) {
            int from = i - kPeriod + 1;
            double high = highest(bars, from, i + 1);
            double low = lowest(bars, from, i + 1);
            double close = bars.get(i).close();
            k[i] = (high == low) ? 50 : 100 * (close - low) / (high - low);
        }
        double[] d = emaOfArray(k, dPeriod);
        return new StochResult(k, d);
    }

    /** ROC (Rate of Change). period=10 */
    public static double[] rocSeries(List<Bar> bars, int period) {
        int n = bars.size();
        double[] out = new double[n];
        for (int i = period; i < n; i++) {
            double prev = bars.get(i - period).close();
            double curr = bars.get(i).close();
            out[i] = (prev == 0) ? 0 : 100 * (curr - prev) / prev;
        }
        return out;
    }

    /** CCI (Commodity Channel Index). period=20 */
    public static double[] cciSeries(List<Bar> bars, int period) {
        int n = bars.size();
        double[] out = new double[n];
        for (int i = period - 1; i < n; i++) {
            int from = i - period + 1;
            double sum = 0;
            for (int j = from; j <= i; j++) {
                double tp = (bars.get(j).high() + bars.get(j).low() + bars.get(j).close()) / 3;
                sum += tp;
            }
            double sma = sum / period;
            double meanDev = 0;
            for (int j = from; j <= i; j++) {
                double tp = (bars.get(j).high() + bars.get(j).low() + bars.get(j).close()) / 3;
                meanDev += Math.abs(tp - sma);
            }
            meanDev /= period;
            out[i] = (meanDev == 0) ? 0 : (sum / period - sma) / (0.015 * meanDev);
        }
        return out;
    }

    /** OBV (On Balance Volume) */
    public static double[] obvSeries(List<Bar> bars) {
        int n = bars.size();
        double[] out = new double[n];
        if (n == 0) return out;
        out[0] = bars.get(0).volume();
        for (int i = 1; i < n; i++) {
            double sign = bars.get(i).close() > bars.get(i - 1).close() ? 1 :
                    bars.get(i).close() < bars.get(i - 1).close() ? -1 : 0;
            out[i] = out[i - 1] + sign * bars.get(i).volume();
        }
        return out;
    }

    /** ADX (Average Directional Index). period=14 */
    public static double[] adxSeries(List<Bar> bars, int period) {
        int n = bars.size();
        double[] out = new double[n];
        if (n < period + 1) return out;
        double[] plusDM = new double[n];
        double[] minusDM = new double[n];
        double[] tr = new double[n];
        for (int i = 1; i < n; i++) {
            double h = bars.get(i).high() - bars.get(i - 1).high();
            double l = bars.get(i - 1).low() - bars.get(i).low();
            plusDM[i] = (h > l && h > 0) ? h : 0;
            minusDM[i] = (l > h && l > 0) ? l : 0;
            double hl = bars.get(i).high() - bars.get(i).low();
            double hc = Math.abs(bars.get(i).high() - bars.get(i - 1).close());
            double lc = Math.abs(bars.get(i).low() - bars.get(i - 1).close());
            tr[i] = Math.max(hl, Math.max(hc, lc));
        }
        double k = 2.0 / (period + 1);
        double atrSum = 0, plusSum = 0, minusSum = 0;
        for (int i = 1; i <= period; i++) {
            atrSum += tr[i];
            plusSum += plusDM[i];
            minusSum += minusDM[i];
        }
        for (int i = period; i < n; i++) {
            if (i > period) {
                atrSum = (tr[i] - atrSum) * k + atrSum;
                plusSum = (plusDM[i] - plusSum) * k + plusSum;
                minusSum = (minusDM[i] - minusSum) * k + minusSum;
            }
            double diPlus = (atrSum == 0) ? 0 : 100 * plusSum / atrSum;
            double diMinus = (atrSum == 0) ? 0 : 100 * minusSum / atrSum;
            double dx = (diPlus + diMinus == 0) ? 0 : 100 * Math.abs(diPlus - diMinus) / (diPlus + diMinus);
            out[i] = (i == period) ? dx : (dx - out[i - 1]) * k + out[i - 1];
        }
        return out;
    }

    public record StochResult(double[] k, double[] d) {}

    public record MacdResult(double[] macdLine, double[] signalLine, double[] histogram) {}

    public record BbResult(double[] upper, double[] middle, double[] lower) {}
}
