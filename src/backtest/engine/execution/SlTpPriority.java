package backtest.engine.execution;

/**
 * 같은 봉에서 손절(SL)과 익절(TP)이 동시에 터치될 수 있을 때의 처리 우선순위.
 * OHLCV 데이터만 있을 때는 intra-bar 시퀀스를 알 수 없으므로 정책으로 결정.
 */
public enum SlTpPriority {
    /** 손절 우선: SL이 먼저 터치된 것으로 간주 (기존 동작) */
    STOP_FIRST,
    /** 익절 우선: TP가 먼저 터치된 것으로 간주 */
    TAKE_PROFIT_FIRST,
    /** 시가 근접도: bar.open이 SL/TP 중 어느 쪽에 더 가까운지로 판단 */
    OPEN_PROXIMITY
}
