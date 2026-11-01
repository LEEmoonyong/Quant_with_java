package backtest.api.job;

import backtest.api.config.JobRepositoryProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Optional;
import java.util.function.UnaryOperator;

/**
 * 파일 기반 Job 저장소.
 * spring.job.repository=file, spring.job.file.base-dir 설정 필요.
 * jobs/{jobId}.meta.json, jobs/{jobId}.result.json 형태로 저장.
 */
@Component
@ConditionalOnProperty(name = "spring.job.repository", havingValue = "file")
public class FileJobRepository implements JobRepository {

    private static final Logger log = LoggerFactory.getLogger(FileJobRepository.class);
    private static final String META_SUFFIX = ".meta.json";
    private static final String RESULT_SUFFIX = ".result.json";

    private final Path baseDir;
    private final ObjectMapper objectMapper;

    public FileJobRepository(@Autowired(required = false) JobRepositoryProperties props) {
        JobRepositoryProperties p = props != null ? props : new JobRepositoryProperties();
        this.baseDir = Path.of(p.getBaseDir()).toAbsolutePath().normalize();
        this.objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        try {
            Files.createDirectories(baseDir);
        } catch (IOException e) {
            throw new IllegalStateException("Job 저장 디렉터리 생성 실패: " + baseDir, e);
        }
        log.info("FileJobRepository 초기화: baseDir={}", baseDir);
    }

    @Override
    public void save(JobMetadata meta, Object result) {
        JobMetadata toSave = meta;
        if (result != null && meta.status() == BacktestJobStatus.COMPLETED) {
            String relPath = sanitize(meta.jobId()) + RESULT_SUFFIX;
            Path resultPath = baseDir.resolve(relPath);
            try {
                Files.createDirectories(resultPath.getParent());
                Files.writeString(resultPath, objectMapper.writeValueAsString(result),
                        StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
                toSave = new JobMetadata(meta.jobId(), meta.type(), meta.status(), meta.progress(),
                        meta.errorLog(), relPath, meta.createdAt(), meta.updatedAt(), meta.completedAt());
            } catch (IOException e) {
                log.error("Job 결과 저장 실패: jobId={}", meta.jobId(), e);
            }
        }
        Path metaPath = metaPath(meta.jobId());
        try {
            Files.createDirectories(metaPath.getParent());
            Files.writeString(metaPath, objectMapper.writeValueAsString(toSave),
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        } catch (IOException e) {
            log.error("Job 메타 저장 실패: jobId={}", meta.jobId(), e);
            throw new IllegalStateException("Job 메타 저장 실패", e);
        }
    }

    @Override
    public Optional<JobRecord> findById(String jobId) {
        Path metaPath = metaPath(jobId);
        if (!Files.exists(metaPath)) return Optional.empty();

        try {
            JobMetadata meta = objectMapper.readValue(Files.readString(metaPath), JobMetadata.class);
            Object result = null;
            if (meta.resultLocation() != null) {
                Path resultPath = baseDir.resolve(meta.resultLocation());
                if (Files.exists(resultPath)) {
                    result = objectMapper.readValue(Files.readString(resultPath), Object.class);
                }
            }
            return Optional.of(new JobRecord(meta, result));
        } catch (IOException e) {
            log.warn("Job 로드 실패: jobId={}", jobId, e);
            return Optional.empty();
        }
    }

    @Override
    public boolean exists(String jobId) {
        return Files.exists(metaPath(jobId));
    }

    @Override
    public void update(String jobId, UnaryOperator<JobMetadata> updater) {
        JobRecord current = getOrThrow(jobId);
        JobMetadata updated = updater.apply(current.metadata());
        save(updated, current.result());
    }

    @Override
    public Optional<JobMetadata> findMetadataById(String jobId) {
        return findById(jobId).map(JobRecord::metadata);
    }

    private Path metaPath(String jobId) {
        return baseDir.resolve(sanitize(jobId) + META_SUFFIX);
    }

    private Path resultPath(String jobId) {
        return baseDir.resolve(sanitize(jobId) + RESULT_SUFFIX);
    }

    private String sanitize(String jobId) {
        return jobId.replaceAll("[^a-zA-Z0-9_-]", "_");
    }
}
