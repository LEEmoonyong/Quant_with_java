package backtest.engine.talib;

/**
 * TA-Lib 포팅 공용 헬퍼.
 *
 * <p><b>출력 규약</b> — 파이썬 {@code talib} 래퍼와 동일하게 맞춘다.
 * <ul>
 *   <li>실수 출력: 워밍업(lookback) 구간은 {@code NaN}</li>
 *   <li>정수 출력: 워밍업 구간은 {@code 0}</li>
 * </ul>
 * 출력 배열 길이는 항상 입력 길이와 같다. 즉 {@code out[i]} 는 {@code i} 번째 봉의 값이며,
 * TA-Lib C API 의 {@code outBegIdx} 만큼 앞으로 당겨지지 않는다.
 */
final class TaUtil {

    private TaUtil() {
    }

    /** TA-Lib {@code TA_IS_ZERO} */
    static boolean isZero(double v) {
        return -0.00000001 < v && v < 0.00000001;
    }

    /** TA-Lib {@code TA_IS_ZERO_OR_NEG} */
    static boolean isZeroOrNeg(double v) {
        return v < 0.00000001;
    }

    static double[] nan(int n) {
        double[] a = new double[n];
        java.util.Arrays.fill(a, Double.NaN);
        return a;
    }

    static int[] zeros(int n) {
        return new int[n];
    }

    /**
     * 워밍업 구간을 뺀 실제 계산 시작 인덱스. 데이터가 lookback 보다 짧으면 -1.
     */
    static int start(int len, int lookback) {
        if (len <= 0 || lookback < 0) return -1;
        return lookback >= len ? -1 : lookback;
    }

    static void requireSameLength(double[]... arrays) {
        int n = arrays[0].length;
        for (double[] a : arrays) {
            if (a.length != n) {
                throw new IllegalArgumentException("입력 배열 길이가 다릅니다: " + n + " vs " + a.length);
            }
        }
    }

    /** period 유효성. TA-Lib 은 범위를 벗어나면 BadParam 을 돌려주는데 여기서는 예외로 알린다. */
    static void requirePeriod(int period, int min, int max) {
        if (period < min || period > max) {
            throw new IllegalArgumentException("기간은 " + min + "~" + max + " 범위여야 합니다: " + period);
        }
    }
}
