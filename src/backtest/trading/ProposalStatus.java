package backtest.trading;

/**
 * 주문 제안의 생애주기.
 *
 * PENDING 상태에서는 어떤 부수효과도 없다. 사용자가 승인해야만 증권사로 전송된다.
 */
public enum ProposalStatus {
    /** 생성됨. 아직 전송되지 않음 (부수효과 없음) */
    PENDING,
    /** 사용자가 승인함. 전송 시도 직전 */
    APPROVED,
    /** 사용자가 거부함. 전송되지 않음 */
    REJECTED,
    /** 증권사로 전송 완료 */
    SUBMITTED,
    /** 전송 시도했으나 실패 */
    FAILED
}
