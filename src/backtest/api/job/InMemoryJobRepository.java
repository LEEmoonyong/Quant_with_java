package backtest.api.job;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;

/**
 * 인메모리 Job 저장소. 기본 구현.
 * spring.job.repository=memory 또는 미설정 시 사용.
 */
@Component
@ConditionalOnProperty(name = "spring.job.repository", havingValue = "memory", matchIfMissing = true)
public class InMemoryJobRepository implements JobRepository {

    private final Map<String, JobRecord> jobs = new ConcurrentHashMap<>();

    @Override
    public void save(JobMetadata meta, Object result) {
        jobs.put(meta.jobId(), new JobRecord(meta, result));
    }

    @Override
    public Optional<JobRecord> findById(String jobId) {
        return Optional.ofNullable(jobs.get(jobId));
    }

    @Override
    public boolean exists(String jobId) {
        return jobs.containsKey(jobId);
    }

    @Override
    public void update(String jobId, UnaryOperator<JobMetadata> updater) {
        JobRecord current = getOrThrow(jobId);
        JobMetadata updated = updater.apply(current.metadata());
        jobs.put(jobId, new JobRecord(updated, current.result()));
    }

    @Override
    public Optional<JobMetadata> findMetadataById(String jobId) {
        return findById(jobId).map(JobRecord::metadata);
    }
}
