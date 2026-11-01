package backtest.engine.execution;

/**
 * 갭 발생 시 stop 주문(손절/익절) 체결가 처리 방식.
 * 전일 종가 대비 갭으로 인해 stop 가격을 지나쳐 열리는 경우, 실전에서는
 * 시초가에 더 불리하게 체결될 수 있음.
 */
public enum StopGapHandling {
    /** 기존 동작: SL/TP 가격에 정확히 체결 */
    EXACT_PRICE,
    /**
     * 갭 불리 체결: 갭으로 stop을 지나쳐 열리면 시초가로 체결.
     * 롱 손절: bar.open < stopPrice 이면 bar.open 체결
     * 숏 손절: bar.open > stopPrice 이면 bar.open 체결
     */
    OPEN_OR_WORSE
}
