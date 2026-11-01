package backtest.engine.talib;

/**
 * TA-Lib C API 의 {@code (outBegIdx, outNBElement, outReal)} 3종 세트에 해당하는 중간 결과.
 *
 * <p>{@code values[j]} 는 입력의 {@code begIdx + j} 번째 원소에 대응한다. 앞쪽 워밍업 구간이
 * 잘려 있으므로 <b>NaN 이 섞이지 않는다</b>. DEMA·TRIX·MACD 처럼 지표를 지표에 다시 먹이는
 * 함수들은 TA-Lib 이 이렇게 잘린 버퍼를 넘기기 때문에, 같은 값을 내려면 여기서도 같은 방식이어야 한다.
 * (NaN 이 남은 전체 길이 배열을 다시 EMA 에 넣으면 값이 전부 오염된다.)
 */
record TaCompact(int begIdx, double[] values) {

    static final TaCompact EMPTY = new TaCompact(0, new double[0]);

    int size() {
        return values.length;
    }

    boolean isEmpty() {
        return values.length == 0;
    }

    /** 길이 {@code n} 의 전체 배열로 펼친다. 워밍업 구간은 NaN. */
    double[] expand(int n) {
        double[] out = TaUtil.nan(n);
        System.arraycopy(values, 0, out, begIdx, Math.min(values.length, n - begIdx));
        return out;
    }
}
