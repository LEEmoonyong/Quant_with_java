package backtest.api.job;

import java.time.Instant;

/**
 * 백테스트 작업 모델.
 */
public record BacktestJob(
        String jobId,
        BacktestJobType type,
        BacktestJobStatus status,
        int progress,
        Object result,
        String errorLog,
        Instant createdAt,
        Instant completedAt
) {
    public static BacktestJob pending(String jobId, BacktestJobType type) {
        return new BacktestJob(jobId, type, BacktestJobStatus.PENDING, 0, null, null, Instant.now(), null);
    }

    public BacktestJob withStatus(BacktestJobStatus status) {
        return new BacktestJob(jobId, type, status, progress, result, errorLog, createdAt, completedAt);
    }

    public BacktestJob withProgress(int progress) {
        return new BacktestJob(jobId, type, status, Math.min(100, Math.max(0, progress)), result, errorLog, createdAt, completedAt);
    }

    public BacktestJob withResult(Object result) {
        return new BacktestJob(jobId, type, BacktestJobStatus.COMPLETED, 100, result, null, createdAt, Instant.now());
    }

    public BacktestJob withFailure(String errorLog) {
        return new BacktestJob(jobId, type, BacktestJobStatus.FAILED, progress, null, errorLog, createdAt, Instant.now());
    }
}
