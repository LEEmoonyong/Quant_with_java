package backtest.engine;

/**
 * 전략이 반환하는 매매 신호.
 */
public enum Signal {
    BUY,    // 롱 진입
    SELL,   // 롱 청산
    SHORT,  // 숏 진입 (공매도)
    COVER,  // 숏 청산
    HOLD
}
