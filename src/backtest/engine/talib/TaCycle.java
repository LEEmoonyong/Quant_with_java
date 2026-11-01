package backtest.engine.talib;

/**
 * Cycle Indicators (Hilbert Transform 계열) + MAMA.
 *
 * <p>TA-Lib 의 HT_* 함수들은 같은 힐베르트 변환 골격을 공유하고 출력만 다르다.
 * 여기서도 {@link Ht} 에 공통 상태를 모으고, 함수별로 필요한 지점에서 값을 꺼낸다.
 * 단계 순서를 바꾸면 값이 달라지므로 C 소스의 호출 순서를 그대로 지켰다.
 */
final class TaCycle {

    private TaCycle() {
    }

    private static final double RAD2DEG = 180.0 / Math.PI;
    private static final double DEG2RAD = Math.PI / 180.0;
    private static final double DEG2RAD_BY_360 = 2.0 * Math.PI;
    private static final int SMOOTH_PRICE_SIZE = 50;

    /** TA-Lib {@code HILBERT_VARIABLES} + {@code DO_HILBERT_TRANSFORM} */
    private static final class Hilbert {
        private static final double A = 0.0962;
        private static final double B = 0.5769;

        private final double[] odd = new double[3];
        private final double[] even = new double[3];
        private double prevOdd, prevEven, prevInputOdd, prevInputEven;
        double value;

        double apply(double input, boolean evenBar, int hilbertIdx, double adjustedPrevPeriod) {
            double tmp = A * input;
            double[] arr = evenBar ? even : odd;
            value = -arr[hilbertIdx];
            arr[hilbertIdx] = tmp;
            value += tmp;
            if (evenBar) {
                value -= prevEven;
                prevEven = B * prevInputEven;
                value += prevEven;
                prevInputEven = input;
            } else {
                value -= prevOdd;
                prevOdd = B * prevInputOdd;
                value += prevOdd;
                prevInputOdd = input;
            }
            value *= adjustedPrevPeriod;
            return value;
        }
    }

    /** 가중이동평균 프라이밍 + 힐베르트 상태. */
    private static final class Ht {
        private final double[] in;
        private int trailingWMAIdx;
        private double periodWMASum, periodWMASub, trailingWMAValue;

        private final Hilbert detrender = new Hilbert();
        private final Hilbert q1 = new Hilbert();
        private final Hilbert jI = new Hilbert();
        private final Hilbert jQ = new Hilbert();
        private int hilbertIdx = 0;

        double period = 0.0;
        double smoothPeriod = 0.0;
        double adjustedPrevPeriod;
        double smoothedValue;

        private double prevI2 = 0, prevQ2 = 0, re = 0, im = 0;
        private double i1ForOddPrev2 = 0, i1ForOddPrev3 = 0;
        private double i1ForEvenPrev2 = 0, i1ForEvenPrev3 = 0;

        double q2, i2;
        /** 이번 봉의 in-phase 값 (HT_PHASOR 출력용) */
        double inPhase;
        /** MAMA 가 쓰는 순간 위상(도) */
        double phaseDeg;

        Ht(double[] in, int startIdx, int lookbackTotal, int primeCount) {
            this.in = in;
            trailingWMAIdx = startIdx - lookbackTotal;
            int today = trailingWMAIdx;
            double t = in[today++];
            periodWMASub = t;
            periodWMASum = t;
            t = in[today++];
            periodWMASub += t;
            periodWMASum += t * 2.0;
            t = in[today++];
            periodWMASub += t;
            periodWMASum += t * 3.0;
            trailingWMAValue = 0.0;
            for (int i = primeCount; i != 0; i--) {
                priceWma(in[today++]);
            }
            this.today = today;
        }

        int today;

        /** TA-Lib {@code DO_PRICE_WMA} */
        double priceWma(double newPrice) {
            periodWMASub += newPrice;
            periodWMASub -= trailingWMAValue;
            periodWMASum += newPrice * 4.0;
            trailingWMAValue = in[trailingWMAIdx++];
            smoothedValue = periodWMASum * 0.1;
            periodWMASum -= periodWMASub;
            return smoothedValue;
        }

        void beginBar() {
            adjustedPrevPeriod = (0.075 * period) + 0.54;
        }

        boolean evenBar() {
            return (today % 2) == 0;
        }

        /** detrender 와 Q1 까지. HT_PHASOR 는 이 시점의 값을 출력한다. */
        void hilbertPart1() {
            boolean even = evenBar();
            detrender.apply(smoothedValue, even, hilbertIdx, adjustedPrevPeriod);
            q1.apply(detrender.value, even, hilbertIdx, adjustedPrevPeriod);
            inPhase = even ? i1ForEvenPrev3 : i1ForOddPrev3;
        }

        /** jI, jQ, Q2, I2 와 I1 파이프라인 회전. */
        void hilbertPart2() {
            boolean even = evenBar();
            double i1prev3 = even ? i1ForEvenPrev3 : i1ForOddPrev3;
            jI.apply(i1prev3, even, hilbertIdx, adjustedPrevPeriod);
            jQ.apply(q1.value, even, hilbertIdx, adjustedPrevPeriod);
            if (even && ++hilbertIdx == 3) hilbertIdx = 0;
            q2 = (0.2 * (q1.value + jI.value)) + (0.8 * prevQ2);
            i2 = (0.2 * (i1prev3 - jQ.value)) + (0.8 * prevI2);
            if (even) {
                i1ForOddPrev3 = i1ForOddPrev2;
                i1ForOddPrev2 = detrender.value;
            } else {
                i1ForEvenPrev3 = i1ForEvenPrev2;
                i1ForEvenPrev2 = detrender.value;
            }
            phaseDeg = i1prev3 != 0.0 ? Math.atan(q1.value / i1prev3) * RAD2DEG : 0.0;
        }

        /** Re/Im 갱신과 지배 주기 추정. */
        void updatePeriod() {
            re = (0.2 * ((i2 * prevI2) + (q2 * prevQ2))) + (0.8 * re);
            im = (0.2 * ((i2 * prevQ2) - (q2 * prevI2))) + (0.8 * im);
            prevQ2 = q2;
            prevI2 = i2;
            double prevPeriod = period;
            if (im != 0.0 && re != 0.0) {
                period = 360.0 / (Math.atan(im / re) * RAD2DEG);
            }
            double limit = 1.5 * prevPeriod;
            if (period > limit) period = limit;
            limit = 0.67 * prevPeriod;
            if (period < limit) period = limit;
            if (period < 6) period = 6;
            else if (period > 50) period = 50;
            period = (0.2 * period) + (0.8 * prevPeriod);
            smoothPeriod = (0.33 * period) + (0.67 * smoothPeriod);
        }
    }

    // ------------------------------------------------------------ HT_DCPERIOD

    static double[] HT_DCPERIOD(double[] real) {
        int n = real.length;
        double[] out = TaUtil.nan(n);
        int lookbackTotal = 32;
        int startIdx = TaUtil.start(n, lookbackTotal);
        if (startIdx < 0) return out;

        Ht ht = new Ht(real, startIdx, lookbackTotal, 9);
        while (ht.today <= n - 1) {
            ht.beginBar();
            ht.priceWma(real[ht.today]);
            ht.hilbertPart1();
            ht.hilbertPart2();
            ht.updatePeriod();
            if (ht.today >= startIdx) out[ht.today] = ht.smoothPeriod;
            ht.today++;
        }
        return out;
    }

    // ------------------------------------------------------------ HT_PHASOR

    static TaOut.Phasor HT_PHASOR(double[] real) {
        int n = real.length;
        double[] inphase = TaUtil.nan(n);
        double[] quadrature = TaUtil.nan(n);
        int lookbackTotal = 32;
        int startIdx = TaUtil.start(n, lookbackTotal);
        if (startIdx < 0) return new TaOut.Phasor(inphase, quadrature);

        Ht ht = new Ht(real, startIdx, lookbackTotal, 9);
        while (ht.today <= n - 1) {
            ht.beginBar();
            ht.priceWma(real[ht.today]);
            ht.hilbertPart1();
            if (ht.today >= startIdx) {
                quadrature[ht.today] = ht.q1.value;
                inphase[ht.today] = ht.inPhase;
            }
            ht.hilbertPart2();
            ht.updatePeriod();
            ht.today++;
        }
        return new TaOut.Phasor(inphase, quadrature);
    }

    // ------------------------------------------------------------ HT_TRENDLINE

    static double[] HT_TRENDLINE(double[] real) {
        int n = real.length;
        double[] out = TaUtil.nan(n);
        int lookbackTotal = 63;
        int startIdx = TaUtil.start(n, lookbackTotal);
        if (startIdx < 0) return out;

        Ht ht = new Ht(real, startIdx, lookbackTotal, 34);
        double iTrend1 = 0, iTrend2 = 0, iTrend3 = 0;
        while (ht.today <= n - 1) {
            ht.beginBar();
            ht.priceWma(real[ht.today]);
            ht.hilbertPart1();
            ht.hilbertPart2();
            ht.updatePeriod();

            int dcPeriodInt = (int) (ht.smoothPeriod + 0.5);
            int idx = ht.today;
            double sum = 0.0;
            for (int i = 0; i < dcPeriodInt; i++) sum += real[idx--];
            if (dcPeriodInt > 0) sum = sum / dcPeriodInt;
            double trendline = (4.0 * sum + 3.0 * iTrend1 + 2.0 * iTrend2 + iTrend3) / 10.0;
            iTrend3 = iTrend2;
            iTrend2 = iTrend1;
            iTrend1 = sum;

            if (ht.today >= startIdx) out[ht.today] = trendline;
            ht.today++;
        }
        return out;
    }

    // ------------------------------------------------------------ 지배 주기 위상 계산 공유

    /** HT_DCPHASE / HT_SINE / HT_TRENDMODE 가 쓰는 위상 계산기. */
    private static final class PhaseCalc {
        private final double[] smoothPrice = new double[SMOOTH_PRICE_SIZE];
        private int idx = 0;
        double dcPhase = 0.0;
        double imagPart = 0.0;

        void push(double smoothedValue) {
            smoothPrice[idx] = smoothedValue;
        }

        void compute(double smoothPeriod) {
            int dcPeriodInt = (int) (smoothPeriod + 0.5);
            double realPart = 0.0;
            imagPart = 0.0;
            int i2 = idx;
            for (int i = 0; i < dcPeriodInt; i++) {
                double angle = ((double) i * DEG2RAD_BY_360) / dcPeriodInt;
                double v = smoothPrice[i2];
                realPart += Math.sin(angle) * v;
                imagPart += Math.cos(angle) * v;
                if (i2 == 0) i2 = SMOOTH_PRICE_SIZE - 1;
                else i2--;
            }
            double abs = Math.abs(imagPart);
            if (abs > 0.0) {
                dcPhase = Math.atan(realPart / imagPart) * RAD2DEG;
            } else if (abs <= 0.01) {
                if (realPart < 0.0) dcPhase -= 90.0;
                else if (realPart > 0.0) dcPhase += 90.0;
            }
            dcPhase += 90.0;
            dcPhase += 360.0 / smoothPeriod;
            if (imagPart < 0.0) dcPhase += 180.0;
            if (dcPhase > 315.0) dcPhase -= 360.0;
        }

        double current() {
            return smoothPrice[idx];
        }

        void next() {
            if (++idx == SMOOTH_PRICE_SIZE) idx = 0;
        }
    }

    static double[] HT_DCPHASE(double[] real) {
        int n = real.length;
        double[] out = TaUtil.nan(n);
        int lookbackTotal = 63;
        int startIdx = TaUtil.start(n, lookbackTotal);
        if (startIdx < 0) return out;

        Ht ht = new Ht(real, startIdx, lookbackTotal, 34);
        PhaseCalc pc = new PhaseCalc();
        while (ht.today <= n - 1) {
            ht.beginBar();
            ht.priceWma(real[ht.today]);
            pc.push(ht.smoothedValue);
            ht.hilbertPart1();
            ht.hilbertPart2();
            ht.updatePeriod();
            pc.compute(ht.smoothPeriod);
            if (ht.today >= startIdx) out[ht.today] = pc.dcPhase;
            pc.next();
            ht.today++;
        }
        return out;
    }

    static TaOut.Sine HT_SINE(double[] real) {
        int n = real.length;
        double[] sine = TaUtil.nan(n);
        double[] leadSine = TaUtil.nan(n);
        int lookbackTotal = 63;
        int startIdx = TaUtil.start(n, lookbackTotal);
        if (startIdx < 0) return new TaOut.Sine(sine, leadSine);

        Ht ht = new Ht(real, startIdx, lookbackTotal, 34);
        PhaseCalc pc = new PhaseCalc();
        while (ht.today <= n - 1) {
            ht.beginBar();
            ht.priceWma(real[ht.today]);
            pc.push(ht.smoothedValue);
            ht.hilbertPart1();
            ht.hilbertPart2();
            ht.updatePeriod();
            pc.compute(ht.smoothPeriod);
            if (ht.today >= startIdx) {
                sine[ht.today] = Math.sin(pc.dcPhase * DEG2RAD);
                leadSine[ht.today] = Math.sin((pc.dcPhase + 45) * DEG2RAD);
            }
            pc.next();
            ht.today++;
        }
        return new TaOut.Sine(sine, leadSine);
    }

    static int[] HT_TRENDMODE(double[] real) {
        int n = real.length;
        int[] out = TaUtil.zeros(n);
        int lookbackTotal = 63;
        int startIdx = TaUtil.start(n, lookbackTotal);
        if (startIdx < 0) return out;

        Ht ht = new Ht(real, startIdx, lookbackTotal, 34);
        PhaseCalc pc = new PhaseCalc();
        double iTrend1 = 0, iTrend2 = 0, iTrend3 = 0;
        double sine = 0, leadSine = 0;
        int daysInTrend = 0;

        while (ht.today <= n - 1) {
            ht.beginBar();
            ht.priceWma(real[ht.today]);
            pc.push(ht.smoothedValue);
            ht.hilbertPart1();
            ht.hilbertPart2();
            ht.updatePeriod();

            double prevDCPhase = pc.dcPhase;
            pc.compute(ht.smoothPeriod);

            double prevSine = sine;
            double prevLeadSine = leadSine;
            sine = Math.sin(pc.dcPhase * DEG2RAD);
            leadSine = Math.sin((pc.dcPhase + 45) * DEG2RAD);

            int dcPeriodInt = (int) (ht.smoothPeriod + 0.5);
            int idx = ht.today;
            double sum = 0.0;
            for (int i = 0; i < dcPeriodInt; i++) sum += real[idx--];
            if (dcPeriodInt > 0) sum = sum / dcPeriodInt;
            double trendline = (4.0 * sum + 3.0 * iTrend1 + 2.0 * iTrend2 + iTrend3) / 10.0;
            iTrend3 = iTrend2;
            iTrend2 = iTrend1;
            iTrend1 = sum;

            int trend = 1;
            if (((sine > leadSine) && (prevSine <= prevLeadSine))
                    || ((sine < leadSine) && (prevSine >= prevLeadSine))) {
                daysInTrend = 0;
                trend = 0;
            }
            daysInTrend++;
            if (daysInTrend < (0.5 * ht.smoothPeriod)) trend = 0;

            double delta = pc.dcPhase - prevDCPhase;
            if (ht.smoothPeriod != 0.0
                    && delta > (0.67 * 360.0 / ht.smoothPeriod)
                    && delta < (1.5 * 360.0 / ht.smoothPeriod)) {
                trend = 0;
            }
            double sp = pc.current();
            if (trendline != 0.0 && Math.abs((sp - trendline) / trendline) >= 0.015) {
                trend = 1;
            }
            if (ht.today >= startIdx) out[ht.today] = trend;
            pc.next();
            ht.today++;
        }
        return out;
    }

    // ------------------------------------------------------------ MAMA

    static TaOut.Mama MAMA(double[] real, double fastlimit, double slowlimit) {
        int n = real.length;
        double[] outMama = TaUtil.nan(n);
        double[] outFama = TaUtil.nan(n);
        int lookbackTotal = 32;
        int startIdx = TaUtil.start(n, lookbackTotal);
        if (startIdx < 0) return new TaOut.Mama(outMama, outFama);

        Ht ht = new Ht(real, startIdx, lookbackTotal, 9);
        double mama = 0.0, fama = 0.0, prevPhase = 0.0;

        while (ht.today <= n - 1) {
            ht.beginBar();
            double todayValue = real[ht.today];
            ht.priceWma(todayValue);
            ht.hilbertPart1();
            ht.hilbertPart2();

            double deltaPhase = prevPhase - ht.phaseDeg;
            prevPhase = ht.phaseDeg;
            if (deltaPhase < 1.0) deltaPhase = 1.0;
            double alpha;
            if (deltaPhase > 1.0) {
                alpha = fastlimit / deltaPhase;
                if (alpha < slowlimit) alpha = slowlimit;
            } else {
                alpha = fastlimit;
            }
            mama = (alpha * todayValue) + ((1 - alpha) * mama);
            double half = alpha * 0.5;
            fama = (half * mama) + ((1 - half) * fama);
            if (ht.today >= startIdx) {
                outMama[ht.today] = mama;
                outFama[ht.today] = fama;
            }
            ht.updatePeriod();
            ht.today++;
        }
        return new TaOut.Mama(outMama, outFama);
    }
}
