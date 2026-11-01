package backtest.engine.talib;

/**
 * TA-Lib {@code MA_Type}. 정수값이 TA-Lib 과 같아야 파이썬에서 그대로 옮겨 쓸 수 있다.
 *
 * <pre>
 * 파이썬: talib.MA(close, timeperiod=12, matype=talib.MA_Type.KAMA)   # 6
 * 자바  : Ta.MA(close, 12, TaMaType.KAMA.code())                      // 6
 * </pre>
 */
public enum TaMaType {
    SMA(0),
    EMA(1),
    WMA(2),
    DEMA(3),
    TEMA(4),
    TRIMA(5),
    KAMA(6),
    MAMA(7),
    T3(8);

    private final int code;

    TaMaType(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static TaMaType of(int code) {
        for (TaMaType t : values()) {
            if (t.code == code) return t;
        }
        throw new IllegalArgumentException("알 수 없는 MA_Type: " + code);
    }
}
