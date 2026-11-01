package backtest.api.job;

/**
 * 백테스트 작업 상태.
 */
public enum BacktestJobStatus {
    PENDING,    // 대기
    RUNNING,    // 실행 중
    COMPLETED,  // 완료
    FAILED,     // 실패
    CANCELLED   // 취소됨
}
