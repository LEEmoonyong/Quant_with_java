package backtest.api.dto;

import backtest.api.job.BacktestJobStatus;
import backtest.api.job.BacktestJobType;

import java.time.Instant;

/**
 * GET /api/jobs/{jobId} 응답. 실행 상태 조회.
 */
public record JobStatusResponseDto(
        String jobId,
        BacktestJobType type,
        BacktestJobStatus status,
        int progress,
        Instant createdAt,
        Instant completedAt,
        String errorLog
) {
    public static JobStatusResponseDto from(backtest.api.job.BacktestJob job) {
        return new JobStatusResponseDto(
                job.jobId(),
                job.type(),
                job.status(),
                job.progress(),
                job.createdAt(),
                job.completedAt(),
                job.errorLog()
        );
    }
}
