package backtest.api.job;

import java.util.Optional;
import java.util.function.UnaryOperator;

/**
 * Job 저장소 추상화.
 * InMemory, File, Redis, PostgreSQL 등 다양한 구현으로 교체 가능.
 */
public interface JobRepository {

    /**
     * Job 메타데이터 저장. 신규 또는 업데이트.
     *
     * @param meta  메타데이터
     * @param result 결과 객체 (null 가능). 영속 저장소는 resultLocation에 저장하고 meta만 보관.
     */
    void save(JobMetadata meta, Object result);

    /**
     * jobId로 Job 조회.
     */
    Optional<JobRecord> findById(String jobId);

    /**
     * Job 조회. 없으면 JobNotFoundException.
     */
    default JobRecord getOrThrow(String jobId) {
        return findById(jobId).orElseThrow(() -> new JobNotFoundException(jobId));
    }

    /**
     * jobId 존재 여부.
     */
    boolean exists(String jobId);

    /**
     * 메타데이터 갱신. 비관적 락 등으로 동시성 보장은 구현체 책임.
     */
    void update(String jobId, UnaryOperator<JobMetadata> updater);

    /**
     * 메타데이터만 조회 (결과 미로드).
     */
    Optional<JobMetadata> findMetadataById(String jobId);
}
