package backtest.engine;

/**
 * 청산 메타: 사유, 보유 바 수, MFE/MAE %.
 */
public record ExitMeta(
        String exitReason,
        int barsHeld,
        double mfePct,
        double maePct
) {
    public static final String EXIT_RULE = "EXIT_RULE";
    public static final String STOP_LOSS = "STOP_LOSS";
    public static final String TAKE_PROFIT = "TAKE_PROFIT";
    public static final String TRAILING_STOP = "TRAILING_STOP";
    public static final String END_OF_TEST = "END_OF_TEST";
    /** 백테스트 종료 시점에 미결 포지션을 마지막 봉 종가로 강제 청산 */
    public static final String FORCE_CLOSE = "FORCE_CLOSE";
}
