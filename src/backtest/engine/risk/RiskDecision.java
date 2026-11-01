package backtest.engine.risk;

/**
 * 리스크 규칙 판정 결과.
 */
public enum RiskDecision {
    /** 진입/청산 허용 */
    ALLOW,
    /** 신규 진입만 차단 */
    BLOCK_ENTRY,
    /** 포지션 강제 청산 후 진입 차단 */
    FORCE_EXIT,
    /** 서킷 브레이커: 전체 거래 중지 */
    CIRCUIT_BREAKER
}
