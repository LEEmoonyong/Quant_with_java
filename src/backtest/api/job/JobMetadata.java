package backtest.api.job;

import java.time.Instant;

/**
 * Job 메타데이터. 영속화 대상.
 * result는 별도 저장 시 resultLocation으로 참조.
 */
public record JobMetadata(
        String jobId,
        BacktestJobType type,
        BacktestJobStatus status,
        int progress,
        String errorLog,
        String resultLocation,
        Instant createdAt,
        Instant updatedAt,
        Instant completedAt
) {
    public static JobMetadata pending(String jobId, BacktestJobType type) {
        Instant now = Instant.now();
        return new JobMetadata(jobId, type, BacktestJobStatus.PENDING, 0, null, null, now, now, null);
    }

    public JobMetadata withStatus(BacktestJobStatus status) {
        return new JobMetadata(jobId, type, status, progress, errorLog, resultLocation, createdAt, Instant.now(), completedAt);
    }

    public JobMetadata withProgress(int progress) {
        return new JobMetadata(jobId, type, status, Math.min(100, Math.max(0, progress)), errorLog, resultLocation, createdAt, Instant.now(), completedAt);
    }

    public JobMetadata withCompleted(String resultLocation) {
        return new JobMetadata(jobId, type, BacktestJobStatus.COMPLETED, 100, null, resultLocation, createdAt, Instant.now(), Instant.now());
    }

    public JobMetadata withFailed(String errorLog) {
        return new JobMetadata(jobId, type, BacktestJobStatus.FAILED, progress, errorLog, null, createdAt, Instant.now(), Instant.now());
    }

    public JobMetadata withCancelled() {
        return new JobMetadata(jobId, type, BacktestJobStatus.CANCELLED, progress, null, null, createdAt, Instant.now(), Instant.now());
    }

    public boolean isTerminal() {
        return status == BacktestJobStatus.COMPLETED
                || status == BacktestJobStatus.FAILED
                || status == BacktestJobStatus.CANCELLED;
    }
}
