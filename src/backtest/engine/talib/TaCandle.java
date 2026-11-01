package backtest.engine.talib;

/**
 * Pattern Recognition — TA-Lib 캔들패턴 61종.
 *
 * <p>출력 규약은 TA-Lib 과 같다: <b>패턴 없음 0, 강세 +100, 약세 -100</b>.
 * 일부 패턴은 방향에 따라 +100/-100 을 모두 낸다.
 *
 * <p>아래 61개 메서드는 TA-Lib C 소스({@code ta_func/ta_CDL*.c})에서 <b>기계적으로 옮긴</b>
 * 것이다. 조건이 10~20개씩 되는 패턴을 손으로 옮기면 반드시 어딘가 틀리기 때문이다.
 * 옮긴 결과는 {@code TaLibParityTest} 가 실제 TA-Lib 출력과 전수 대조한다.
 * 조건식의 줄바꿈도 원본을 따라 두어, C 소스와 나란히 놓고 비교할 수 있게 했다.
 *
 * <p>"몸통이 길다", "꼬리가 아주 짧다" 의 기준은 {@link TaCandleSettings} 참고.
 * 전부 <b>직전 N 봉 평균 대비</b>라서, 같은 봉이라도 앞선 봉들에 따라 판정이 달라진다.
 */
final class TaCandle {

    private final double[] open;
    private final double[] high;
    private final double[] low;
    private final double[] close;
    private final int n;

    TaCandle(double[] open, double[] high, double[] low, double[] close) {
        TaUtil.requireSameLength(open, high, low, close);
        this.open = open;
        this.high = high;
        this.low = low;
        this.close = close;
        this.n = close.length;
    }

    // ---------------------------------------------------------------- 봉 계측 (ta_utility.h 매크로)

    private double realBody(int i) {
        return Math.abs(close[i] - open[i]);
    }

    private double upperShadow(int i) {
        return high[i] - (close[i] >= open[i] ? close[i] : open[i]);
    }

    private double lowerShadow(int i) {
        return (close[i] >= open[i] ? open[i] : close[i]) - low[i];
    }

    private double hlRange(int i) {
        return high[i] - low[i];
    }

    /** 양봉 1, 음봉 -1. 시가=종가는 양봉으로 본다(TA-Lib 규약). */
    private int color(int i) {
        return close[i] >= open[i] ? 1 : -1;
    }

    private boolean realBodyGapUp(int i2, int i1) {
        return Math.min(open[i2], close[i2]) > Math.max(open[i1], close[i1]);
    }

    private boolean realBodyGapDown(int i2, int i1) {
        return Math.max(open[i2], close[i2]) < Math.min(open[i1], close[i1]);
    }

    private boolean candleGapUp(int i2, int i1) {
        return low[i2] > high[i1];
    }

    private boolean candleGapDown(int i2, int i1) {
        return high[i2] < low[i1];
    }

    private double range(TaCandleSettings s, int i) {
        return switch (s.rangeType) {
            case REAL_BODY -> realBody(i);
            case HIGH_LOW -> hlRange(i);
            case SHADOWS -> upperShadow(i) + lowerShadow(i);
        };
    }

    /**
     * "직전 avgPeriod 봉 평균" 을 굴려서 들고 다니는 누적합.
     *
     * <p>매번 다시 더하지 않고 TA-Lib 처럼 더하고 빼는 이유는, 누산 순서가 다르면
     * 부동소수점 끝자리가 갈리고 그게 임계값 비교를 뒤집을 수 있기 때문이다.
     *
     * @param offset 기준 봉이 현재 봉에서 몇 칸 뒤인지. 예를 들어 3봉 패턴의 첫 봉이면 2.
     */
    private final class Total {
        private final TaCandleSettings setting;
        private final int offset;
        private double total;
        private int trailingIdx;

        Total(TaCandleSettings setting, int offset, int startIdx) {
            this.setting = setting;
            this.offset = offset;
            this.trailingIdx = startIdx - setting.avgPeriod;
            for (int i = trailingIdx; i < startIdx; i++) {
                total += range(setting, i - offset);
            }
        }

        /** TA-Lib {@code TA_CANDLEAVERAGE} */
        double avg(int i) {
            double base = setting.avgPeriod != 0 ? total / setting.avgPeriod : range(setting, i);
            double div = setting.rangeType == TaCandleSettings.RangeType.SHADOWS ? 2.0 : 1.0;
            return setting.factor * base / div;
        }

        /**
         * 창을 한 칸 민다. 패턴 판정이 끝난 <b>뒤에</b> 호출해야 한다 —
         * avgPeriod 가 0 이 아니라는 건 "현재 봉을 뺀 직전 봉들과 비교" 라는 뜻이기 때문이다.
         */
        void advance(int i) {
            if (setting.avgPeriod == 0) return;
            total += range(setting, i - offset) - range(setting, trailingIdx - offset);
            trailingIdx++;
        }
    }

    // ---------------------------------------------------------------- 패턴 61종

    int[] CDL2CROWS() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 12);
        if (startIdx < 0) return out;
        Total bodyLong = new Total(TaCandleSettings.BODY_LONG, 2, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (color(i-2) == 1 &&
                    realBody(i-2) > bodyLong.avg(i-2) &&
                    color(i-1) == -1 &&
                    realBodyGapUp(i-1,i-2) &&
                    color(i) == -1 &&
                    open[i] < open[i-1] && open[i] > close[i-1] &&
                    close[i] > open[i-2] && close[i] < close[i-2]) {
                out[i] = -100;
            } else {
                out[i] = 0;
            }
            bodyLong.advance(i);
        }
        return out;
    }

    int[] CDL3BLACKCROWS() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 13);
        if (startIdx < 0) return out;
        Total shadowVeryShort2 = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 2, startIdx);
        Total shadowVeryShort1 = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 1, startIdx);
        Total shadowVeryShort0 = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (color(i-3) == 1 &&
                    color(i-2) == -1 &&
                    lowerShadow(i-2) < shadowVeryShort2.avg(i-2) &&
                    color(i-1) == -1 &&
                    lowerShadow(i-1) < shadowVeryShort1.avg(i-1) &&
                    color(i) == -1 &&
                    lowerShadow(i) < shadowVeryShort0.avg(i) &&
                    open[i-1] < open[i-2] && open[i-1] > close[i-2] &&
                    open[i] < open[i-1] && open[i] > close[i-1] &&
                    high[i-3] > close[i-2] &&
                    close[i-2] > close[i-1] &&
                    close[i-1] > close[i]) {
                out[i] = -100;
            } else {
                out[i] = 0;
            }
            shadowVeryShort2.advance(i);
            shadowVeryShort1.advance(i);
            shadowVeryShort0.advance(i);
        }
        return out;
    }

    int[] CDL3INSIDE() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 12);
        if (startIdx < 0) return out;
        Total bodyLong = new Total(TaCandleSettings.BODY_LONG, 2, startIdx);
        Total bodyShort = new Total(TaCandleSettings.BODY_SHORT, 1, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i-2) > bodyLong.avg(i-2) &&
                    realBody(i-1) <= bodyShort.avg(i-1) &&
                    Math.max( close[i-1], open[i-1] ) < Math.max( close[i-2], open[i-2] ) &&
                    Math.min( close[i-1], open[i-1] ) > Math.min( close[i-2], open[i-2] ) &&
                    ( ( color(i-2) == 1 && color(i) == -1 && close[i] < open[i-2] )
                    ||
                    ( color(i-2) == -1 && color(i) == 1 && close[i] > open[i-2] )
                    )) {
                out[i] = -color(i-2) * 100;
            } else {
                out[i] = 0;
            }
            bodyLong.advance(i);
            bodyShort.advance(i);
        }
        return out;
    }

    int[] CDL3LINESTRIKE() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 8);
        if (startIdx < 0) return out;
        Total near3 = new Total(TaCandleSettings.NEAR, 3, startIdx);
        Total near2 = new Total(TaCandleSettings.NEAR, 2, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (color(i-3) == color(i-2) &&
                    color(i-2) == color(i-1) &&
                    color(i) == -color(i-1) &&
                    open[i-2] >= Math.min( open[i-3], close[i-3] ) - near3.avg(i-3) &&
                    open[i-2] <= Math.max( open[i-3], close[i-3] ) + near3.avg(i-3) &&
                    open[i-1] >= Math.min( open[i-2], close[i-2] ) - near2.avg(i-2) &&
                    open[i-1] <= Math.max( open[i-2], close[i-2] ) + near2.avg(i-2) &&
                    (
                    (
                    color(i-1) == 1 &&
                    close[i-1] > close[i-2] && close[i-2] > close[i-3] &&
                    open[i] > close[i-1] &&
                    close[i] < open[i-3]
                    ) ||
                    (
                    color(i-1) == -1 &&
                    close[i-1] < close[i-2] && close[i-2] < close[i-3] &&
                    open[i] < close[i-1] &&
                    close[i] > open[i-3]
                    )
                    )) {
                out[i] = color(i-1) * 100;
            } else {
                out[i] = 0;
            }
            near3.advance(i);
            near2.advance(i);
        }
        return out;
    }

    int[] CDL3OUTSIDE() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 3);
        if (startIdx < 0) return out;
        for (int i = startIdx; i < n; i++) {
            if (( color(i-1) == 1 && color(i-2) == -1 &&
                    close[i-1] > open[i-2] && open[i-1] < close[i-2] &&
                    close[i] > close[i-1]
                    )
                    ||
                    ( color(i-1) == -1 && color(i-2) == 1 &&
                    open[i-1] > close[i-2] && close[i-1] < open[i-2] &&
                    close[i] < close[i-1]
                    )) {
                out[i] = color(i-1) * 100;
            } else {
                out[i] = 0;
            }
        }
        return out;
    }

    int[] CDL3STARSINSOUTH() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 12);
        if (startIdx < 0) return out;
        Total bodyLong = new Total(TaCandleSettings.BODY_LONG, 2, startIdx);
        Total shadowLong = new Total(TaCandleSettings.SHADOW_LONG, 2, startIdx);
        Total shadowVeryShort1 = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 1, startIdx);
        Total shadowVeryShort0 = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 0, startIdx);
        Total bodyShort = new Total(TaCandleSettings.BODY_SHORT, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (color(i-2) == -1 &&
                    color(i-1) == -1 &&
                    color(i) == -1 &&
                    realBody(i-2) > bodyLong.avg(i-2) &&
                    lowerShadow(i-2) > shadowLong.avg(i-2) &&
                    realBody(i-1) < realBody(i-2) &&
                    open[i-1] > close[i-2] && open[i-1] <= high[i-2] &&
                    low[i-1] < close[i-2] &&
                    low[i-1] >= low[i-2] &&
                    lowerShadow(i-1) > shadowVeryShort1.avg(i-1) &&
                    realBody(i) < bodyShort.avg(i) &&
                    lowerShadow(i) < shadowVeryShort0.avg(i) &&
                    upperShadow(i) < shadowVeryShort0.avg(i) &&
                    low[i] > low[i-1] && high[i] < high[i-1]) {
                out[i] = 100;
            } else {
                out[i] = 0;
            }
            bodyLong.advance(i);
            shadowLong.advance(i);
            shadowVeryShort1.advance(i);
            shadowVeryShort0.advance(i);
            bodyShort.advance(i);
        }
        return out;
    }

    int[] CDL3WHITESOLDIERS() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 12);
        if (startIdx < 0) return out;
        Total shadowVeryShort2 = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 2, startIdx);
        Total shadowVeryShort1 = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 1, startIdx);
        Total shadowVeryShort0 = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 0, startIdx);
        Total near2 = new Total(TaCandleSettings.NEAR, 2, startIdx);
        Total near1 = new Total(TaCandleSettings.NEAR, 1, startIdx);
        Total far2 = new Total(TaCandleSettings.FAR, 2, startIdx);
        Total far1 = new Total(TaCandleSettings.FAR, 1, startIdx);
        Total bodyShort = new Total(TaCandleSettings.BODY_SHORT, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (color(i-2) == 1 &&
                    upperShadow(i-2) < shadowVeryShort2.avg(i-2) &&
                    color(i-1) == 1 &&
                    upperShadow(i-1) < shadowVeryShort1.avg(i-1) &&
                    color(i) == 1 &&
                    upperShadow(i) < shadowVeryShort0.avg(i) &&
                    close[i] > close[i-1] && close[i-1] > close[i-2] &&
                    open[i-1] > open[i-2] &&
                    open[i-1] <= close[i-2] + near2.avg(i-2) &&
                    open[i] > open[i-1] &&
                    open[i] <= close[i-1] + near1.avg(i-1) &&
                    realBody(i-1) > realBody(i-2) - far2.avg(i-2) &&
                    realBody(i) > realBody(i-1) - far1.avg(i-1) &&
                    realBody(i) > bodyShort.avg(i)) {
                out[i] = 100;
            } else {
                out[i] = 0;
            }
            shadowVeryShort2.advance(i);
            shadowVeryShort1.advance(i);
            shadowVeryShort0.advance(i);
            near2.advance(i);
            near1.advance(i);
            far2.advance(i);
            far1.advance(i);
            bodyShort.advance(i);
        }
        return out;
    }

    int[] CDLABANDONEDBABY(double penetration) {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 12);
        if (startIdx < 0) return out;
        Total bodyLong = new Total(TaCandleSettings.BODY_LONG, 2, startIdx);
        Total bodyDoji = new Total(TaCandleSettings.BODY_DOJI, 1, startIdx);
        Total bodyShort = new Total(TaCandleSettings.BODY_SHORT, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i-2) > bodyLong.avg(i-2) &&
                    realBody(i-1) <= bodyDoji.avg(i-1) &&
                    realBody(i) > bodyShort.avg(i) &&
                    ( ( color(i-2) == 1 &&
                    color(i) == -1 &&
                    close[i] < close[i-2] - realBody(i-2) * penetration &&
                    candleGapUp(i-1,i-2) &&
                    candleGapDown(i,i-1)
                    )
                    ||
                    (
                    color(i-2) == -1 &&
                    color(i) == 1 &&
                    close[i] > close[i-2] + realBody(i-2) * penetration &&
                    candleGapDown(i-1,i-2) &&
                    candleGapUp(i,i-1)
                    )
                    )) {
                out[i] = color(i) * 100;
            } else {
                out[i] = 0;
            }
            bodyLong.advance(i);
            bodyDoji.advance(i);
            bodyShort.advance(i);
        }
        return out;
    }

    int[] CDLADVANCEBLOCK() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 12);
        if (startIdx < 0) return out;
        Total shadowShort2 = new Total(TaCandleSettings.SHADOW_SHORT, 2, startIdx);
        Total shadowShort1 = new Total(TaCandleSettings.SHADOW_SHORT, 1, startIdx);
        Total shadowShort0 = new Total(TaCandleSettings.SHADOW_SHORT, 0, startIdx);
        Total shadowLong1 = new Total(TaCandleSettings.SHADOW_LONG, 1, startIdx);
        Total shadowLong0 = new Total(TaCandleSettings.SHADOW_LONG, 0, startIdx);
        Total near2 = new Total(TaCandleSettings.NEAR, 2, startIdx);
        Total near1 = new Total(TaCandleSettings.NEAR, 1, startIdx);
        Total far2 = new Total(TaCandleSettings.FAR, 2, startIdx);
        Total far1 = new Total(TaCandleSettings.FAR, 1, startIdx);
        Total bodyLong = new Total(TaCandleSettings.BODY_LONG, 2, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (color(i-2) == 1 &&
                    color(i-1) == 1 &&
                    color(i) == 1 &&
                    close[i] > close[i-1] && close[i-1] > close[i-2] &&
                    open[i-1] > open[i-2] &&
                    open[i-1] <= close[i-2] + near2.avg(i-2) &&
                    open[i] > open[i-1] &&
                    open[i] <= close[i-1] + near1.avg(i-1) &&
                    realBody(i-2) > bodyLong.avg(i-2) &&
                    upperShadow(i-2) < shadowShort2.avg(i-2) &&
                    (
                    (
                    realBody(i-1) < realBody(i-2) - far2.avg(i-2) &&
                    realBody(i) < realBody(i-1) + near1.avg(i-1)
                    ) ||
                    (
                    realBody(i) < realBody(i-1) - far1.avg(i-1)
                    ) ||
                    (
                    realBody(i) < realBody(i-1) &&
                    realBody(i-1) < realBody(i-2) &&
                    (
                    upperShadow(i) > shadowShort0.avg(i) ||
                    upperShadow(i-1) > shadowShort1.avg(i-1)
                    )
                    ) ||
                    (
                    realBody(i) < realBody(i-1) &&
                    upperShadow(i) > shadowLong0.avg(i)
                    )
                    )) {
                out[i] = -100;
            } else {
                out[i] = 0;
            }
            shadowShort2.advance(i);
            shadowShort1.advance(i);
            shadowShort0.advance(i);
            shadowLong1.advance(i);
            shadowLong0.advance(i);
            near2.advance(i);
            near1.advance(i);
            far2.advance(i);
            far1.advance(i);
            bodyLong.advance(i);
        }
        return out;
    }

    int[] CDLBELTHOLD() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 10);
        if (startIdx < 0) return out;
        Total bodyLong = new Total(TaCandleSettings.BODY_LONG, 0, startIdx);
        Total shadowVeryShort = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i) > bodyLong.avg(i) &&
                    (
                    (
                    color(i) == 1 &&
                    lowerShadow(i) < shadowVeryShort.avg(i)
                    ) ||
                    (
                    color(i) == -1 &&
                    upperShadow(i) < shadowVeryShort.avg(i)
                    )
                    )) {
                out[i] = color(i) * 100;
            } else {
                out[i] = 0;
            }
            bodyLong.advance(i);
            shadowVeryShort.advance(i);
        }
        return out;
    }

    int[] CDLBREAKAWAY() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 14);
        if (startIdx < 0) return out;
        Total bodyLong = new Total(TaCandleSettings.BODY_LONG, 4, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i-4) > bodyLong.avg(i-4) &&
                    color(i-4) == color(i-3) &&
                    color(i-3) == color(i-1) &&
                    color(i-1) == -color(i) &&
                    (
                    ( color(i-4) == -1 &&
                    realBodyGapDown(i-3,i-4) &&
                    high[i-2] < high[i-3] && low[i-2] < low[i-3] &&
                    high[i-1] < high[i-2] && low[i-1] < low[i-2] &&
                    close[i] > open[i-3] && close[i] < close[i-4]
                    )
                    ||
                    ( color(i-4) == 1 &&
                    realBodyGapUp(i-3,i-4) &&
                    high[i-2] > high[i-3] && low[i-2] > low[i-3] &&
                    high[i-1] > high[i-2] && low[i-1] > low[i-2] &&
                    close[i] < open[i-3] && close[i] > close[i-4]
                    )
                    )) {
                out[i] = color(i) * 100;
            } else {
                out[i] = 0;
            }
            bodyLong.advance(i);
        }
        return out;
    }

    int[] CDLCLOSINGMARUBOZU() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 10);
        if (startIdx < 0) return out;
        Total bodyLong = new Total(TaCandleSettings.BODY_LONG, 0, startIdx);
        Total shadowVeryShort = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i) > bodyLong.avg(i) &&
                    (
                    (
                    color(i) == 1 &&
                    upperShadow(i) < shadowVeryShort.avg(i)
                    ) ||
                    (
                    color(i) == -1 &&
                    lowerShadow(i) < shadowVeryShort.avg(i)
                    )
                    )) {
                out[i] = color(i) * 100;
            } else {
                out[i] = 0;
            }
            bodyLong.advance(i);
            shadowVeryShort.advance(i);
        }
        return out;
    }

    int[] CDLCONCEALBABYSWALL() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 13);
        if (startIdx < 0) return out;
        Total shadowVeryShort3 = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 3, startIdx);
        Total shadowVeryShort2 = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 2, startIdx);
        Total shadowVeryShort1 = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 1, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (color(i-3) == -1 &&
                    color(i-2) == -1 &&
                    color(i-1) == -1 &&
                    color(i) == -1 &&
                    lowerShadow(i-3) < shadowVeryShort3.avg(i-3) &&
                    upperShadow(i-3) < shadowVeryShort3.avg(i-3) &&
                    lowerShadow(i-2) < shadowVeryShort2.avg(i-2) &&
                    upperShadow(i-2) < shadowVeryShort2.avg(i-2) &&
                    realBodyGapDown(i-1,i-2) &&
                    upperShadow(i-1) > shadowVeryShort1.avg(i-1) &&
                    high[i-1] > close[i-2] &&
                    high[i] > high[i-1] && low[i] < low[i-1]) {
                out[i] = 100;
            } else {
                out[i] = 0;
            }
            shadowVeryShort3.advance(i);
            shadowVeryShort2.advance(i);
            shadowVeryShort1.advance(i);
        }
        return out;
    }

    int[] CDLCOUNTERATTACK() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 11);
        if (startIdx < 0) return out;
        Total equal = new Total(TaCandleSettings.EQUAL, 1, startIdx);
        Total bodyLong1 = new Total(TaCandleSettings.BODY_LONG, 1, startIdx);
        Total bodyLong0 = new Total(TaCandleSettings.BODY_LONG, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (color(i-1) == -color(i) &&
                    realBody(i-1) > bodyLong1.avg(i-1) &&
                    realBody(i) > bodyLong0.avg(i) &&
                    close[i] <= close[i-1] + equal.avg(i-1) &&
                    close[i] >= close[i-1] - equal.avg(i-1)) {
                out[i] = color(i) * 100;
            } else {
                out[i] = 0;
            }
            equal.advance(i);
            bodyLong1.advance(i);
            bodyLong0.advance(i);
        }
        return out;
    }

    int[] CDLDARKCLOUDCOVER(double penetration) {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 11);
        if (startIdx < 0) return out;
        Total bodyLong = new Total(TaCandleSettings.BODY_LONG, 1, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (color(i-1) == 1 &&
                    realBody(i-1) > bodyLong.avg(i-1) &&
                    color(i) == -1 &&
                    open[i] > high[i-1] &&
                    close[i] > open[i-1] &&
                    close[i] < close[i-1] - realBody(i-1) * penetration) {
                out[i] = -100;
            } else {
                out[i] = 0;
            }
            bodyLong.advance(i);
        }
        return out;
    }

    int[] CDLDOJI() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 10);
        if (startIdx < 0) return out;
        Total bodyDoji = new Total(TaCandleSettings.BODY_DOJI, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i) <= bodyDoji.avg(i)) {
                out[i] = 100;
            } else {
                out[i] = 0;
            }
            bodyDoji.advance(i);
        }
        return out;
    }

    int[] CDLDOJISTAR() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 11);
        if (startIdx < 0) return out;
        Total bodyLong = new Total(TaCandleSettings.BODY_LONG, 1, startIdx);
        Total bodyDoji = new Total(TaCandleSettings.BODY_DOJI, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i-1) > bodyLong.avg(i-1) &&
                    realBody(i) <= bodyDoji.avg(i) &&
                    ( ( color(i-1) == 1 && realBodyGapUp(i,i-1) )
                    ||
                    ( color(i-1) == -1 && realBodyGapDown(i,i-1) )
                    )) {
                out[i] = -color(i-1) * 100;
            } else {
                out[i] = 0;
            }
            bodyLong.advance(i);
            bodyDoji.advance(i);
        }
        return out;
    }

    int[] CDLDRAGONFLYDOJI() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 10);
        if (startIdx < 0) return out;
        Total bodyDoji = new Total(TaCandleSettings.BODY_DOJI, 0, startIdx);
        Total shadowVeryShort = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i) <= bodyDoji.avg(i) &&
                    upperShadow(i) < shadowVeryShort.avg(i) &&
                    lowerShadow(i) > shadowVeryShort.avg(i)) {
                out[i] = 100;
            } else {
                out[i] = 0;
            }
            bodyDoji.advance(i);
            shadowVeryShort.advance(i);
        }
        return out;
    }

    int[] CDLENGULFING() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 2);
        if (startIdx < 0) return out;
        for (int i = startIdx; i < n; i++) {
            if (( color(i) == 1 && color(i-1) == -1 &&
                    ( ( close[i] >= open[i-1] && open[i] < close[i-1] ) ||
                    ( close[i] > open[i-1] && open[i] <= close[i-1] )
                    )
                    )
                    ||
                    ( color(i) == -1 && color(i-1) == 1 &&
                    ( ( open[i] >= close[i-1] && close[i] < open[i-1] ) ||
                    ( open[i] > close[i-1] && close[i] <= open[i-1] )
                    )
                    )) {
                if (open[i] != close[i-1] && close[i] != open[i-1]) {
                    out[i] = color(i) * 100;
                } else {
                    out[i] = color(i) * 80;
                }
            } else {
                out[i] = 0;
            }
        }
        return out;
    }

    int[] CDLEVENINGDOJISTAR(double penetration) {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 12);
        if (startIdx < 0) return out;
        Total bodyLong = new Total(TaCandleSettings.BODY_LONG, 2, startIdx);
        Total bodyDoji = new Total(TaCandleSettings.BODY_DOJI, 1, startIdx);
        Total bodyShort = new Total(TaCandleSettings.BODY_SHORT, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i-2) > bodyLong.avg(i-2) &&
                    color(i-2) == 1 &&
                    realBody(i-1) <= bodyDoji.avg(i-1) &&
                    realBodyGapUp(i-1,i-2) &&
                    realBody(i) > bodyShort.avg(i) &&
                    color(i) == -1 &&
                    close[i] < close[i-2] - realBody(i-2) * penetration) {
                out[i] = -100;
            } else {
                out[i] = 0;
            }
            bodyLong.advance(i);
            bodyDoji.advance(i);
            bodyShort.advance(i);
        }
        return out;
    }

    int[] CDLEVENINGSTAR(double penetration) {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 12);
        if (startIdx < 0) return out;
        Total bodyLong = new Total(TaCandleSettings.BODY_LONG, 2, startIdx);
        Total bodyShort = new Total(TaCandleSettings.BODY_SHORT, 1, startIdx);
        Total bodyShort2 = new Total(TaCandleSettings.BODY_SHORT, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i-2) > bodyLong.avg(i-2) &&
                    color(i-2) == 1 &&
                    realBody(i-1) <= bodyShort.avg(i-1) &&
                    realBodyGapUp(i-1,i-2) &&
                    realBody(i) > bodyShort2.avg(i) &&
                    color(i) == -1 &&
                    close[i] < close[i-2] - realBody(i-2) * penetration) {
                out[i] = -100;
            } else {
                out[i] = 0;
            }
            bodyLong.advance(i);
            bodyShort.advance(i);
            bodyShort2.advance(i);
        }
        return out;
    }

    int[] CDLGAPSIDESIDEWHITE() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 7);
        if (startIdx < 0) return out;
        Total near = new Total(TaCandleSettings.NEAR, 1, startIdx);
        Total equal = new Total(TaCandleSettings.EQUAL, 1, startIdx);
        for (int i = startIdx; i < n; i++) {
            if ((
                    ( realBodyGapUp(i-1,i-2) && realBodyGapUp(i,i-2) )
                    ||
                    ( realBodyGapDown(i-1,i-2) && realBodyGapDown(i,i-2) )
                    ) &&
                    color(i-1) == 1 &&
                    color(i) == 1 &&
                    realBody(i) >= realBody(i-1) - near.avg(i-1) &&
                    realBody(i) <= realBody(i-1) + near.avg(i-1) &&
                    open[i] >= open[i-1] - equal.avg(i-1) &&
                    open[i] <= open[i-1] + equal.avg(i-1)) {
                out[i] = ( realBodyGapUp(i-1,i-2) ? 100 : -100 );
            } else {
                out[i] = 0;
            }
            near.advance(i);
            equal.advance(i);
        }
        return out;
    }

    int[] CDLGRAVESTONEDOJI() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 10);
        if (startIdx < 0) return out;
        Total bodyDoji = new Total(TaCandleSettings.BODY_DOJI, 0, startIdx);
        Total shadowVeryShort = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i) <= bodyDoji.avg(i) &&
                    lowerShadow(i) < shadowVeryShort.avg(i) &&
                    upperShadow(i) > shadowVeryShort.avg(i)) {
                out[i] = 100;
            } else {
                out[i] = 0;
            }
            bodyDoji.advance(i);
            shadowVeryShort.advance(i);
        }
        return out;
    }

    int[] CDLHAMMER() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 11);
        if (startIdx < 0) return out;
        Total bodyShort = new Total(TaCandleSettings.BODY_SHORT, 0, startIdx);
        Total shadowLong = new Total(TaCandleSettings.SHADOW_LONG, 0, startIdx);
        Total shadowVeryShort = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 0, startIdx);
        Total near = new Total(TaCandleSettings.NEAR, 1, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i) < bodyShort.avg(i) &&
                    lowerShadow(i) > shadowLong.avg(i) &&
                    upperShadow(i) < shadowVeryShort.avg(i) &&
                    Math.min( close[i], open[i] ) <= low[i-1] + near.avg(i-1)) {
                out[i] = 100;
            } else {
                out[i] = 0;
            }
            bodyShort.advance(i);
            shadowLong.advance(i);
            shadowVeryShort.advance(i);
            near.advance(i);
        }
        return out;
    }

    int[] CDLHANGINGMAN() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 11);
        if (startIdx < 0) return out;
        Total bodyShort = new Total(TaCandleSettings.BODY_SHORT, 0, startIdx);
        Total shadowLong = new Total(TaCandleSettings.SHADOW_LONG, 0, startIdx);
        Total shadowVeryShort = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 0, startIdx);
        Total near = new Total(TaCandleSettings.NEAR, 1, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i) < bodyShort.avg(i) &&
                    lowerShadow(i) > shadowLong.avg(i) &&
                    upperShadow(i) < shadowVeryShort.avg(i) &&
                    Math.min( close[i], open[i] ) >= high[i-1] - near.avg(i-1)) {
                out[i] = -100;
            } else {
                out[i] = 0;
            }
            bodyShort.advance(i);
            shadowLong.advance(i);
            shadowVeryShort.advance(i);
            near.advance(i);
        }
        return out;
    }

    int[] CDLHARAMI() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 11);
        if (startIdx < 0) return out;
        Total bodyLong = new Total(TaCandleSettings.BODY_LONG, 1, startIdx);
        Total bodyShort = new Total(TaCandleSettings.BODY_SHORT, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i-1) > bodyLong.avg(i-1) &&
                    realBody(i) <= bodyShort.avg(i)) {
                if (Math.max( close[i], open[i] ) < Math.max( close[i-1], open[i-1] ) &&
                        Math.min( close[i], open[i] ) > Math.min( close[i-1], open[i-1] )) {
                    out[i] = -color(i-1) * 100;
                } else if (Math.max( close[i], open[i] ) <= Math.max( close[i-1], open[i-1] ) &&
                        Math.min( close[i], open[i] ) >= Math.min( close[i-1], open[i-1] )) {
                    out[i] = -color(i-1) * 80;
                } else {
                    out[i] = 0;
                }
            } else {
                out[i] = 0;
            }
            bodyLong.advance(i);
            bodyShort.advance(i);
        }
        return out;
    }

    int[] CDLHARAMICROSS() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 11);
        if (startIdx < 0) return out;
        Total bodyLong = new Total(TaCandleSettings.BODY_LONG, 1, startIdx);
        Total bodyDoji = new Total(TaCandleSettings.BODY_DOJI, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i-1) > bodyLong.avg(i-1) &&
                    realBody(i) <= bodyDoji.avg(i)) {
                if (Math.max( close[i], open[i] ) < Math.max( close[i-1], open[i-1] ) &&
                        Math.min( close[i], open[i] ) > Math.min( close[i-1], open[i-1] )) {
                    out[i] = -color(i-1) * 100;
                } else if (Math.max( close[i], open[i] ) <= Math.max( close[i-1], open[i-1] ) &&
                        Math.min( close[i], open[i] ) >= Math.min( close[i-1], open[i-1] )) {
                    out[i] = -color(i-1) * 80;
                } else {
                    out[i] = 0;
                }
            } else {
                out[i] = 0;
            }
            bodyLong.advance(i);
            bodyDoji.advance(i);
        }
        return out;
    }

    int[] CDLHIGHWAVE() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 10);
        if (startIdx < 0) return out;
        Total bodyShort = new Total(TaCandleSettings.BODY_SHORT, 0, startIdx);
        Total shadowVeryLong = new Total(TaCandleSettings.SHADOW_VERY_LONG, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i) < bodyShort.avg(i) &&
                    upperShadow(i) > shadowVeryLong.avg(i) &&
                    lowerShadow(i) > shadowVeryLong.avg(i)) {
                out[i] = color(i) * 100;
            } else {
                out[i] = 0;
            }
            bodyShort.advance(i);
            shadowVeryLong.advance(i);
        }
        return out;
    }

    int[] CDLHIKKAKE() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 5);
        if (startIdx < 0) return out;
        int patternIdx = 0;
        int patternResult = 0;
        // 히카케는 "직전에 성립한 패턴"을 3봉까지 끌고 간다. 그래서 출력 시작 전에
        // 3봉을 먼저 돌려 patternIdx/patternResult 를 채워 둔다(TA-Lib 원본과 동일).
        for (int i = startIdx - 3; i < startIdx; i++) {
            if (high[i-1] < high[i-2] && low[i-1] > low[i-2] &&
                    ( ( high[i] < high[i-1] && low[i] < low[i-1] )
                    ||
                    ( high[i] > high[i-1] && low[i] > low[i-1] )
                    )) {
                patternResult = 100 * ( high[i] < high[i-1] ? 1 : -1 );
                patternIdx = i;
            } else if (i <= patternIdx+3 &&
                    ( ( patternResult > 0 && close[i] > high[patternIdx-1] )
                    ||
                    ( patternResult < 0 && close[i] < low[patternIdx-1] )
                    )) {
                patternIdx = 0;
            }
        }
        for (int i = startIdx; i < n; i++) {
            if (high[i-1] < high[i-2] && low[i-1] > low[i-2] &&
                    ( ( high[i] < high[i-1] && low[i] < low[i-1] )
                    ||
                    ( high[i] > high[i-1] && low[i] > low[i-1] )
                    )) {
                patternResult = 100 * ( high[i] < high[i-1] ? 1 : -1 );
                patternIdx = i;
                out[i] = patternResult;
            } else if (i <= patternIdx+3 &&
                    ( ( patternResult > 0 && close[i] > high[patternIdx-1] )
                    ||
                    ( patternResult < 0 && close[i] < low[patternIdx-1] )
                    )) {
                out[i] = patternResult + 100 * ( patternResult > 0 ? 1 : -1 );
                patternIdx = 0;
            } else {
                out[i] = 0;
            }
        }
        return out;
    }

    int[] CDLHIKKAKEMOD() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 10);
        if (startIdx < 0) return out;
        // 워밍업 3봉을 먼저 돌리므로 창을 3봉 앞에서 시작한다(TA-Lib 원본과 같은 정렬).
        Total near = new Total(TaCandleSettings.NEAR, 2, startIdx - 3);
        int patternIdx = 0;
        int patternResult = 0;
        for (int i = startIdx - 3; i < startIdx; i++) {
            if (high[i-2] < high[i-3] && low[i-2] > low[i-3] &&
                    high[i-1] < high[i-2] && low[i-1] > low[i-2] &&
                    ( ( high[i] < high[i-1] && low[i] < low[i-1] &&
                    close[i-2] <= low[i-2] + near.avg(i-2)
                    )
                    ||
                    ( high[i] > high[i-1] && low[i] > low[i-1] &&
                    close[i-2] >= high[i-2] - near.avg(i-2)
                    )
                    )) {
                patternResult = 100 * ( high[i] < high[i-1] ? 1 : -1 );
                patternIdx = i;
            } else if (i <= patternIdx+3 &&
                    ( ( patternResult > 0 && close[i] > high[patternIdx-1] )
                    ||
                    ( patternResult < 0 && close[i] < low[patternIdx-1] )
                    )) {
                patternIdx = 0;
            }
            near.advance(i);
        }
        for (int i = startIdx; i < n; i++) {
            if (high[i-2] < high[i-3] && low[i-2] > low[i-3] &&
                    high[i-1] < high[i-2] && low[i-1] > low[i-2] &&
                    ( ( high[i] < high[i-1] && low[i] < low[i-1] &&
                    close[i-2] <= low[i-2] + near.avg(i-2)
                    )
                    ||
                    ( high[i] > high[i-1] && low[i] > low[i-1] &&
                    close[i-2] >= high[i-2] - near.avg(i-2)
                    )
                    )) {
                patternResult = 100 * ( high[i] < high[i-1] ? 1 : -1 );
                patternIdx = i;
                out[i] = patternResult;
            } else if (i <= patternIdx+3 &&
                    ( ( patternResult > 0 && close[i] > high[patternIdx-1] )
                    ||
                    ( patternResult < 0 && close[i] < low[patternIdx-1] )
                    )) {
                out[i] = patternResult + 100 * ( patternResult > 0 ? 1 : -1 );
                patternIdx = 0;
            } else {
                out[i] = 0;
            }
            near.advance(i);
        }
        return out;
    }

    int[] CDLHOMINGPIGEON() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 11);
        if (startIdx < 0) return out;
        Total bodyLong = new Total(TaCandleSettings.BODY_LONG, 1, startIdx);
        Total bodyShort = new Total(TaCandleSettings.BODY_SHORT, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (color(i-1) == -1 &&
                    color(i) == -1 &&
                    realBody(i-1) > bodyLong.avg(i-1) &&
                    realBody(i) <= bodyShort.avg(i) &&
                    open[i] < open[i-1] &&
                    close[i] > close[i-1]) {
                out[i] = 100;
            } else {
                out[i] = 0;
            }
            bodyLong.advance(i);
            bodyShort.advance(i);
        }
        return out;
    }

    int[] CDLIDENTICAL3CROWS() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 12);
        if (startIdx < 0) return out;
        Total shadowVeryShort2 = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 2, startIdx);
        Total shadowVeryShort1 = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 1, startIdx);
        Total shadowVeryShort0 = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 0, startIdx);
        Total equal2 = new Total(TaCandleSettings.EQUAL, 2, startIdx);
        Total equal1 = new Total(TaCandleSettings.EQUAL, 1, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (color(i-2) == -1 &&
                    lowerShadow(i-2) < shadowVeryShort2.avg(i-2) &&
                    color(i-1) == -1 &&
                    lowerShadow(i-1) < shadowVeryShort1.avg(i-1) &&
                    color(i) == -1 &&
                    lowerShadow(i) < shadowVeryShort0.avg(i) &&
                    close[i-2] > close[i-1] &&
                    close[i-1] > close[i] &&
                    open[i-1] <= close[i-2] + equal2.avg(i-2) &&
                    open[i-1] >= close[i-2] - equal2.avg(i-2) &&
                    open[i] <= close[i-1] + equal1.avg(i-1) &&
                    open[i] >= close[i-1] - equal1.avg(i-1)) {
                out[i] = -100;
            } else {
                out[i] = 0;
            }
            shadowVeryShort2.advance(i);
            shadowVeryShort1.advance(i);
            shadowVeryShort0.advance(i);
            equal2.advance(i);
            equal1.advance(i);
        }
        return out;
    }

    int[] CDLINNECK() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 11);
        if (startIdx < 0) return out;
        Total equal = new Total(TaCandleSettings.EQUAL, 1, startIdx);
        Total bodyLong = new Total(TaCandleSettings.BODY_LONG, 1, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (color(i-1) == -1 &&
                    realBody(i-1) > bodyLong.avg(i-1) &&
                    color(i) == 1 &&
                    open[i] < low[i-1] &&
                    close[i] <= close[i-1] + equal.avg(i-1) &&
                    close[i] >= close[i-1]) {
                out[i] = -100;
            } else {
                out[i] = 0;
            }
            equal.advance(i);
            bodyLong.advance(i);
        }
        return out;
    }

    int[] CDLINVERTEDHAMMER() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 11);
        if (startIdx < 0) return out;
        Total bodyShort = new Total(TaCandleSettings.BODY_SHORT, 0, startIdx);
        Total shadowLong = new Total(TaCandleSettings.SHADOW_LONG, 0, startIdx);
        Total shadowVeryShort = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i) < bodyShort.avg(i) &&
                    upperShadow(i) > shadowLong.avg(i) &&
                    lowerShadow(i) < shadowVeryShort.avg(i) &&
                    realBodyGapDown(i, i-1)) {
                out[i] = 100;
            } else {
                out[i] = 0;
            }
            bodyShort.advance(i);
            shadowLong.advance(i);
            shadowVeryShort.advance(i);
        }
        return out;
    }

    int[] CDLKICKING() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 11);
        if (startIdx < 0) return out;
        Total shadowVeryShort1 = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 1, startIdx);
        Total shadowVeryShort0 = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 0, startIdx);
        Total bodyLong1 = new Total(TaCandleSettings.BODY_LONG, 1, startIdx);
        Total bodyLong0 = new Total(TaCandleSettings.BODY_LONG, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (color(i-1) == -color(i) &&
                    realBody(i-1) > bodyLong1.avg(i-1) &&
                    upperShadow(i-1) < shadowVeryShort1.avg(i-1) &&
                    lowerShadow(i-1) < shadowVeryShort1.avg(i-1) &&
                    realBody(i) > bodyLong0.avg(i) &&
                    upperShadow(i) < shadowVeryShort0.avg(i) &&
                    lowerShadow(i) < shadowVeryShort0.avg(i) &&
                    (
                    ( color(i-1) == -1 && candleGapUp(i,i-1) )
                    ||
                    ( color(i-1) == 1 && candleGapDown(i,i-1) )
                    )) {
                out[i] = color(i) * 100;
            } else {
                out[i] = 0;
            }
            shadowVeryShort1.advance(i);
            shadowVeryShort0.advance(i);
            bodyLong1.advance(i);
            bodyLong0.advance(i);
        }
        return out;
    }

    int[] CDLKICKINGBYLENGTH() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 11);
        if (startIdx < 0) return out;
        Total shadowVeryShort1 = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 1, startIdx);
        Total shadowVeryShort0 = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 0, startIdx);
        Total bodyLong1 = new Total(TaCandleSettings.BODY_LONG, 1, startIdx);
        Total bodyLong0 = new Total(TaCandleSettings.BODY_LONG, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (color(i-1) == -color(i) &&
                    realBody(i-1) > bodyLong1.avg(i-1) &&
                    upperShadow(i-1) < shadowVeryShort1.avg(i-1) &&
                    lowerShadow(i-1) < shadowVeryShort1.avg(i-1) &&
                    realBody(i) > bodyLong0.avg(i) &&
                    upperShadow(i) < shadowVeryShort0.avg(i) &&
                    lowerShadow(i) < shadowVeryShort0.avg(i) &&
                    (
                    ( color(i-1) == -1 && candleGapUp(i,i-1) )
                    ||
                    ( color(i-1) == 1 && candleGapDown(i,i-1) )
                    )) {
                out[i] = color( ( realBody(i) > realBody(i-1) ? i : i-1 ) ) * 100;
            } else {
                out[i] = 0;
            }
            shadowVeryShort1.advance(i);
            shadowVeryShort0.advance(i);
            bodyLong1.advance(i);
            bodyLong0.advance(i);
        }
        return out;
    }

    int[] CDLLADDERBOTTOM() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 14);
        if (startIdx < 0) return out;
        Total shadowVeryShort = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 1, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (color(i-4) == -1 && color(i-3) == -1 && color(i-2) == -1 &&
                    open[i-4] > open[i-3] && open[i-3] > open[i-2] &&
                    close[i-4] > close[i-3] && close[i-3] > close[i-2] &&
                    color(i-1) == -1 &&
                    upperShadow(i-1) > shadowVeryShort.avg(i-1) &&
                    color(i) == 1 &&
                    open[i] > open[i-1] &&
                    close[i] > high[i-1]) {
                out[i] = 100;
            } else {
                out[i] = 0;
            }
            shadowVeryShort.advance(i);
        }
        return out;
    }

    int[] CDLLONGLEGGEDDOJI() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 10);
        if (startIdx < 0) return out;
        Total bodyDoji = new Total(TaCandleSettings.BODY_DOJI, 0, startIdx);
        Total shadowLong = new Total(TaCandleSettings.SHADOW_LONG, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i) <= bodyDoji.avg(i) &&
                    ( lowerShadow(i) > shadowLong.avg(i)
                    ||
                    upperShadow(i) > shadowLong.avg(i)
                    )) {
                out[i] = 100;
            } else {
                out[i] = 0;
            }
            bodyDoji.advance(i);
            shadowLong.advance(i);
        }
        return out;
    }

    int[] CDLLONGLINE() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 10);
        if (startIdx < 0) return out;
        Total bodyLong = new Total(TaCandleSettings.BODY_LONG, 0, startIdx);
        Total shadowShort = new Total(TaCandleSettings.SHADOW_SHORT, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i) > bodyLong.avg(i) &&
                    upperShadow(i) < shadowShort.avg(i) &&
                    lowerShadow(i) < shadowShort.avg(i)) {
                out[i] = color(i) * 100;
            } else {
                out[i] = 0;
            }
            bodyLong.advance(i);
            shadowShort.advance(i);
        }
        return out;
    }

    int[] CDLMARUBOZU() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 10);
        if (startIdx < 0) return out;
        Total bodyLong = new Total(TaCandleSettings.BODY_LONG, 0, startIdx);
        Total shadowVeryShort = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i) > bodyLong.avg(i) &&
                    upperShadow(i) < shadowVeryShort.avg(i) &&
                    lowerShadow(i) < shadowVeryShort.avg(i)) {
                out[i] = color(i) * 100;
            } else {
                out[i] = 0;
            }
            bodyLong.advance(i);
            shadowVeryShort.advance(i);
        }
        return out;
    }

    int[] CDLMATCHINGLOW() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 6);
        if (startIdx < 0) return out;
        Total equal = new Total(TaCandleSettings.EQUAL, 1, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (color(i-1) == -1 &&
                    color(i) == -1 &&
                    close[i] <= close[i-1] + equal.avg(i-1) &&
                    close[i] >= close[i-1] - equal.avg(i-1)) {
                out[i] = 100;
            } else {
                out[i] = 0;
            }
            equal.advance(i);
        }
        return out;
    }

    int[] CDLMATHOLD(double penetration) {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 14);
        if (startIdx < 0) return out;
        Total bodyShort3 = new Total(TaCandleSettings.BODY_SHORT, 3, startIdx);
        Total bodyShort2 = new Total(TaCandleSettings.BODY_SHORT, 2, startIdx);
        Total bodyShort1 = new Total(TaCandleSettings.BODY_SHORT, 1, startIdx);
        Total bodyLong4 = new Total(TaCandleSettings.BODY_LONG, 4, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i-4) > bodyLong4.avg(i-4) &&
                    realBody(i-3) < bodyShort3.avg(i-3) &&
                    realBody(i-2) < bodyShort2.avg(i-2) &&
                    realBody(i-1) < bodyShort1.avg(i-1) &&
                    color(i-4) == 1 &&
                    color(i-3) == -1 &&
                    color(i) == 1 &&
                    realBodyGapUp(i-3,i-4) &&
                    Math.min(open[i-2], close[i-2]) < close[i-4] &&
                    Math.min(open[i-1], close[i-1]) < close[i-4] &&
                    Math.min(open[i-2], close[i-2]) > close[i-4] - realBody(i-4) * penetration &&
                    Math.min(open[i-1], close[i-1]) > close[i-4] - realBody(i-4) * penetration &&
                    Math.max(close[i-2], open[i-2]) < open[i-3] &&
                    Math.max(close[i-1], open[i-1]) < Math.max(close[i-2], open[i-2]) &&
                    open[i] > close[i-1] &&
                    close[i] > Math.max(Math.max(high[i-3], high[i-2]), high[i-1])) {
                out[i] = 100;
            } else {
                out[i] = 0;
            }
            bodyShort3.advance(i);
            bodyShort2.advance(i);
            bodyShort1.advance(i);
            bodyLong4.advance(i);
        }
        return out;
    }

    int[] CDLMORNINGDOJISTAR(double penetration) {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 12);
        if (startIdx < 0) return out;
        Total bodyLong = new Total(TaCandleSettings.BODY_LONG, 2, startIdx);
        Total bodyDoji = new Total(TaCandleSettings.BODY_DOJI, 1, startIdx);
        Total bodyShort = new Total(TaCandleSettings.BODY_SHORT, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i-2) > bodyLong.avg(i-2) &&
                    color(i-2) == -1 &&
                    realBody(i-1) <= bodyDoji.avg(i-1) &&
                    realBodyGapDown(i-1,i-2) &&
                    realBody(i) > bodyShort.avg(i) &&
                    color(i) == 1 &&
                    close[i] > close[i-2] + realBody(i-2) * penetration) {
                out[i] = 100;
            } else {
                out[i] = 0;
            }
            bodyLong.advance(i);
            bodyDoji.advance(i);
            bodyShort.advance(i);
        }
        return out;
    }

    int[] CDLMORNINGSTAR(double penetration) {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 12);
        if (startIdx < 0) return out;
        Total bodyLong = new Total(TaCandleSettings.BODY_LONG, 2, startIdx);
        Total bodyShort = new Total(TaCandleSettings.BODY_SHORT, 1, startIdx);
        Total bodyShort2 = new Total(TaCandleSettings.BODY_SHORT, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i-2) > bodyLong.avg(i-2) &&
                    color(i-2) == -1 &&
                    realBody(i-1) <= bodyShort.avg(i-1) &&
                    realBodyGapDown(i-1,i-2) &&
                    realBody(i) > bodyShort2.avg(i) &&
                    color(i) == 1 &&
                    close[i] > close[i-2] + realBody(i-2) * penetration) {
                out[i] = 100;
            } else {
                out[i] = 0;
            }
            bodyLong.advance(i);
            bodyShort.advance(i);
            bodyShort2.advance(i);
        }
        return out;
    }

    int[] CDLONNECK() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 11);
        if (startIdx < 0) return out;
        Total equal = new Total(TaCandleSettings.EQUAL, 1, startIdx);
        Total bodyLong = new Total(TaCandleSettings.BODY_LONG, 1, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (color(i-1) == -1 &&
                    realBody(i-1) > bodyLong.avg(i-1) &&
                    color(i) == 1 &&
                    open[i] < low[i-1] &&
                    close[i] <= low[i-1] + equal.avg(i-1) &&
                    close[i] >= low[i-1] - equal.avg(i-1)) {
                out[i] = -100;
            } else {
                out[i] = 0;
            }
            equal.advance(i);
            bodyLong.advance(i);
        }
        return out;
    }

    int[] CDLPIERCING() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 11);
        if (startIdx < 0) return out;
        Total bodyLong1 = new Total(TaCandleSettings.BODY_LONG, 1, startIdx);
        Total bodyLong0 = new Total(TaCandleSettings.BODY_LONG, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (color(i-1) == -1 &&
                    realBody(i-1) > bodyLong1.avg(i-1) &&
                    color(i) == 1 &&
                    realBody(i) > bodyLong0.avg(i) &&
                    open[i] < low[i-1] &&
                    close[i] < open[i-1] &&
                    close[i] > close[i-1] + realBody(i-1) * 0.5) {
                out[i] = 100;
            } else {
                out[i] = 0;
            }
            bodyLong1.advance(i);
            bodyLong0.advance(i);
        }
        return out;
    }

    int[] CDLRICKSHAWMAN() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 10);
        if (startIdx < 0) return out;
        Total bodyDoji = new Total(TaCandleSettings.BODY_DOJI, 0, startIdx);
        Total shadowLong = new Total(TaCandleSettings.SHADOW_LONG, 0, startIdx);
        Total near = new Total(TaCandleSettings.NEAR, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i) <= bodyDoji.avg(i) &&
                    lowerShadow(i) > shadowLong.avg(i) &&
                    upperShadow(i) > shadowLong.avg(i) &&
                    (
                    Math.min( open[i], close[i] )
                    <= low[i] + hlRange(i) / 2 + near.avg(i)
                    &&
                    Math.max( open[i], close[i] )
                    >= low[i] + hlRange(i) / 2 - near.avg(i)
                    )) {
                out[i] = 100;
            } else {
                out[i] = 0;
            }
            bodyDoji.advance(i);
            shadowLong.advance(i);
            near.advance(i);
        }
        return out;
    }

    int[] CDLRISEFALL3METHODS() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 14);
        if (startIdx < 0) return out;
        Total bodyShort3 = new Total(TaCandleSettings.BODY_SHORT, 3, startIdx);
        Total bodyShort2 = new Total(TaCandleSettings.BODY_SHORT, 2, startIdx);
        Total bodyShort1 = new Total(TaCandleSettings.BODY_SHORT, 1, startIdx);
        Total bodyLong4 = new Total(TaCandleSettings.BODY_LONG, 4, startIdx);
        Total bodyLong0 = new Total(TaCandleSettings.BODY_LONG, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i-4) > bodyLong4.avg(i-4) &&
                    realBody(i-3) < bodyShort3.avg(i-3) &&
                    realBody(i-2) < bodyShort2.avg(i-2) &&
                    realBody(i-1) < bodyShort1.avg(i-1) &&
                    realBody(i)   > bodyLong0.avg(i) &&
                    color(i-4) == -color(i-3) &&
                    color(i-3) ==  color(i-2) &&
                    color(i-2) ==  color(i-1) &&
                    color(i-1) == -color(i) &&
                    Math.min(open[i-3], close[i-3]) < high[i-4] && Math.max(open[i-3], close[i-3]) > low[i-4] &&
                    Math.min(open[i-2], close[i-2]) < high[i-4] && Math.max(open[i-2], close[i-2]) > low[i-4] &&
                    Math.min(open[i-1], close[i-1]) < high[i-4] && Math.max(open[i-1], close[i-1]) > low[i-4] &&
                    close[i-2] * color(i-4) < close[i-3] * color(i-4) &&
                    close[i-1] * color(i-4) < close[i-2] * color(i-4) &&
                    open[i] * color(i-4) > close[i-1] * color(i-4) &&
                    close[i] * color(i-4) > close[i-4] * color(i-4)) {
                out[i] = 100 * color(i-4);
            } else {
                out[i] = 0;
            }
            bodyShort3.advance(i);
            bodyShort2.advance(i);
            bodyShort1.advance(i);
            bodyLong4.advance(i);
            bodyLong0.advance(i);
        }
        return out;
    }

    int[] CDLSEPARATINGLINES() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 11);
        if (startIdx < 0) return out;
        Total shadowVeryShort = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 0, startIdx);
        Total bodyLong = new Total(TaCandleSettings.BODY_LONG, 0, startIdx);
        Total equal = new Total(TaCandleSettings.EQUAL, 1, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (color(i-1) == -color(i) &&
                    open[i] <= open[i-1] + equal.avg(i-1) &&
                    open[i] >= open[i-1] - equal.avg(i-1) &&
                    realBody(i) > bodyLong.avg(i) &&
                    (
                    ( color(i) == 1 &&
                    lowerShadow(i) < shadowVeryShort.avg(i)
                    )
                    ||
                    ( color(i) == -1 &&
                    upperShadow(i) < shadowVeryShort.avg(i)
                    )
                    )) {
                out[i] = color(i) * 100;
            } else {
                out[i] = 0;
            }
            shadowVeryShort.advance(i);
            bodyLong.advance(i);
            equal.advance(i);
        }
        return out;
    }

    int[] CDLSHOOTINGSTAR() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 11);
        if (startIdx < 0) return out;
        Total bodyShort = new Total(TaCandleSettings.BODY_SHORT, 0, startIdx);
        Total shadowLong = new Total(TaCandleSettings.SHADOW_LONG, 0, startIdx);
        Total shadowVeryShort = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i) < bodyShort.avg(i) &&
                    upperShadow(i) > shadowLong.avg(i) &&
                    lowerShadow(i) < shadowVeryShort.avg(i) &&
                    realBodyGapUp(i, i-1)) {
                out[i] = -100;
            } else {
                out[i] = 0;
            }
            bodyShort.advance(i);
            shadowLong.advance(i);
            shadowVeryShort.advance(i);
        }
        return out;
    }

    int[] CDLSHORTLINE() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 10);
        if (startIdx < 0) return out;
        Total bodyShort = new Total(TaCandleSettings.BODY_SHORT, 0, startIdx);
        Total shadowShort = new Total(TaCandleSettings.SHADOW_SHORT, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i) < bodyShort.avg(i) &&
                    upperShadow(i) < shadowShort.avg(i) &&
                    lowerShadow(i) < shadowShort.avg(i)) {
                out[i] = color(i) * 100;
            } else {
                out[i] = 0;
            }
            bodyShort.advance(i);
            shadowShort.advance(i);
        }
        return out;
    }

    int[] CDLSPINNINGTOP() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 10);
        if (startIdx < 0) return out;
        Total bodyShort = new Total(TaCandleSettings.BODY_SHORT, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i) < bodyShort.avg(i) &&
                    upperShadow(i) > realBody(i) &&
                    lowerShadow(i) > realBody(i)) {
                out[i] = color(i) * 100;
            } else {
                out[i] = 0;
            }
            bodyShort.advance(i);
        }
        return out;
    }

    int[] CDLSTALLEDPATTERN() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 12);
        if (startIdx < 0) return out;
        Total bodyLong2 = new Total(TaCandleSettings.BODY_LONG, 2, startIdx);
        Total bodyLong1 = new Total(TaCandleSettings.BODY_LONG, 1, startIdx);
        Total bodyShort = new Total(TaCandleSettings.BODY_SHORT, 0, startIdx);
        Total shadowVeryShort = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 1, startIdx);
        Total near2 = new Total(TaCandleSettings.NEAR, 2, startIdx);
        Total near1 = new Total(TaCandleSettings.NEAR, 1, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (color(i-2) == 1 &&
                    color(i-1) == 1 &&
                    color(i) == 1 &&
                    close[i] > close[i-1] && close[i-1] > close[i-2] &&
                    realBody(i-2) > bodyLong2.avg(i-2) &&
                    realBody(i-1) > bodyLong1.avg(i-1) &&
                    upperShadow(i-1) < shadowVeryShort.avg(i-1) &&
                    open[i-1] > open[i-2] &&
                    open[i-1] <= close[i-2] + near2.avg(i-2) &&
                    realBody(i) < bodyShort.avg(i) &&
                    open[i] >= close[i-1] - realBody(i) - near1.avg(i-1)) {
                out[i] = -100;
            } else {
                out[i] = 0;
            }
            bodyLong2.advance(i);
            bodyLong1.advance(i);
            bodyShort.advance(i);
            shadowVeryShort.advance(i);
            near2.advance(i);
            near1.advance(i);
        }
        return out;
    }

    int[] CDLSTICKSANDWICH() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 7);
        if (startIdx < 0) return out;
        Total equal = new Total(TaCandleSettings.EQUAL, 2, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (color(i-2) == -1 &&
                    color(i-1) == 1 &&
                    color(i) == -1 &&
                    low[i-1] > close[i-2] &&
                    close[i] <= close[i-2] + equal.avg(i-2) &&
                    close[i] >= close[i-2] - equal.avg(i-2)) {
                out[i] = 100;
            } else {
                out[i] = 0;
            }
            equal.advance(i);
        }
        return out;
    }

    int[] CDLTAKURI() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 10);
        if (startIdx < 0) return out;
        Total bodyDoji = new Total(TaCandleSettings.BODY_DOJI, 0, startIdx);
        Total shadowVeryShort = new Total(TaCandleSettings.SHADOW_VERY_SHORT, 0, startIdx);
        Total shadowVeryLong = new Total(TaCandleSettings.SHADOW_VERY_LONG, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i) <= bodyDoji.avg(i) &&
                    upperShadow(i) < shadowVeryShort.avg(i) &&
                    lowerShadow(i) > shadowVeryLong.avg(i)) {
                out[i] = 100;
            } else {
                out[i] = 0;
            }
            bodyDoji.advance(i);
            shadowVeryShort.advance(i);
            shadowVeryLong.advance(i);
        }
        return out;
    }

    int[] CDLTASUKIGAP() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 7);
        if (startIdx < 0) return out;
        Total near = new Total(TaCandleSettings.NEAR, 1, startIdx);
        for (int i = startIdx; i < n; i++) {
            if ((
                    realBodyGapUp(i-1,i-2) &&
                    color(i-1) == 1 &&
                    color(i) == -1 &&
                    open[i] < close[i-1] && open[i] > open[i-1] &&
                    close[i] < open[i-1] &&
                    close[i] > Math.max(close[i-2], open[i-2]) &&
                    Math.abs(realBody(i-1) - realBody(i)) < near.avg(i-1)
                    ) ||
                    (
                    realBodyGapDown(i-1,i-2) &&
                    color(i-1) == -1 &&
                    color(i) == 1 &&
                    open[i] < open[i-1] && open[i] > close[i-1] &&
                    close[i] > open[i-1] &&
                    close[i] < Math.min(close[i-2], open[i-2]) &&
                    Math.abs(realBody(i-1) - realBody(i)) < near.avg(i-1)
                    )) {
                out[i] = color(i-1) * 100;
            } else {
                out[i] = 0;
            }
            near.advance(i);
        }
        return out;
    }

    int[] CDLTHRUSTING() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 11);
        if (startIdx < 0) return out;
        Total equal = new Total(TaCandleSettings.EQUAL, 1, startIdx);
        Total bodyLong = new Total(TaCandleSettings.BODY_LONG, 1, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (color(i-1) == -1 &&
                    realBody(i-1) > bodyLong.avg(i-1) &&
                    color(i) == 1 &&
                    open[i] < low[i-1] &&
                    close[i] > close[i-1] + equal.avg(i-1) &&
                    close[i] <= close[i-1] + realBody(i-1) * 0.5) {
                out[i] = -100;
            } else {
                out[i] = 0;
            }
            equal.advance(i);
            bodyLong.advance(i);
        }
        return out;
    }

    int[] CDLTRISTAR() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 12);
        if (startIdx < 0) return out;
        Total bodyDoji = new Total(TaCandleSettings.BODY_DOJI, 2, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i-2) <= bodyDoji.avg(i-2) &&
                    realBody(i-1) <= bodyDoji.avg(i-2) &&
                    realBody(i) <= bodyDoji.avg(i-2)) {
                out[i] = 0;
                if (realBodyGapUp(i-1,i-2)
                        &&
                        Math.max(open[i],close[i]) < Math.max(open[i-1],close[i-1])) {
                    out[i] = -100;
                }
                if (realBodyGapDown(i-1,i-2)
                        &&
                        Math.min(open[i],close[i]) > Math.min(open[i-1],close[i-1])) {
                    out[i] = +100;
                }
            } else {
                out[i] = 0;
            }
            bodyDoji.advance(i);
        }
        return out;
    }

    int[] CDLUNIQUE3RIVER() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 12);
        if (startIdx < 0) return out;
        Total bodyLong = new Total(TaCandleSettings.BODY_LONG, 2, startIdx);
        Total bodyShort = new Total(TaCandleSettings.BODY_SHORT, 0, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (realBody(i-2) > bodyLong.avg(i-2) &&
                    color(i-2) == -1 &&
                    color(i-1) == -1 &&
                    close[i-1] > close[i-2] && open[i-1] <= open[i-2] &&
                    low[i-1] < low[i-2] &&
                    realBody(i) < bodyShort.avg(i) &&
                    color(i) == 1 &&
                    open[i] > low[i-1]) {
                out[i] = 100;
            } else {
                out[i] = 0;
            }
            bodyLong.advance(i);
            bodyShort.advance(i);
        }
        return out;
    }

    int[] CDLUPSIDEGAP2CROWS() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 12);
        if (startIdx < 0) return out;
        Total bodyLong = new Total(TaCandleSettings.BODY_LONG, 2, startIdx);
        Total bodyShort = new Total(TaCandleSettings.BODY_SHORT, 1, startIdx);
        for (int i = startIdx; i < n; i++) {
            if (color(i-2) == 1 &&
                    realBody(i-2) > bodyLong.avg(i-2) &&
                    color(i-1) == -1 &&
                    realBody(i-1) <= bodyShort.avg(i-1) &&
                    realBodyGapUp(i-1,i-2) &&
                    color(i) == -1 &&
                    open[i] > open[i-1] && close[i] < close[i-1] &&
                    close[i] > close[i-2]) {
                out[i] = -100;
            } else {
                out[i] = 0;
            }
            bodyLong.advance(i);
            bodyShort.advance(i);
        }
        return out;
    }

    int[] CDLXSIDEGAP3METHODS() {
        int[] out = TaUtil.zeros(n);
        int startIdx = TaUtil.start(n, 2);
        if (startIdx < 0) return out;
        for (int i = startIdx; i < n; i++) {
            if (color(i-2) == color(i-1) &&
                    color(i-1) == -color(i) &&
                    open[i] < Math.max(close[i-1], open[i-1]) &&
                    open[i] > Math.min(close[i-1], open[i-1]) &&
                    close[i] < Math.max(close[i-2], open[i-2]) &&
                    close[i] > Math.min(close[i-2], open[i-2]) &&
                    ( (
                    color(i-2) == 1 &&
                    realBodyGapUp(i-1,i-2)
                    ) ||
                    (
                    color(i-2) == -1 &&
                    realBodyGapDown(i-1,i-2)
                    )
                    )) {
                out[i] = color(i-2) * 100;
            } else {
                out[i] = 0;
            }
        }
        return out;
    }
}
