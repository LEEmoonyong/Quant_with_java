package backtest.api.job;

/**
 * 저장소에서 조회한 Job 레코드.
 * metadata + 로드된 result(선택).
 */
public record JobRecord(
        JobMetadata metadata,
        Object result
) {
    public String jobId() {
        return metadata.jobId();
    }

    public BacktestJobStatus status() {
        return metadata.status();
    }

    public int progress() {
        return metadata.progress();
    }

    public Object result() {
        return result;
    }

    /**
     * BacktestJob 형태로 변환 (기존 API 호환).
     */
    public BacktestJob toBacktestJob() {
        return new BacktestJob(
                metadata.jobId(),
                metadata.type(),
                metadata.status(),
                metadata.progress(),
                result,
                metadata.errorLog(),
                metadata.createdAt(),
                metadata.completedAt()
        );
    }
}
