package backtest.api.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Job 저장소 설정.
 * spring.job.file.base-dir 등.
 */
@ConfigurationProperties(prefix = "spring.job.file")
public class JobRepositoryProperties {

    /**
     * 파일 저장 디렉터리. 기본 jobs/
     */
    private String baseDir = "jobs";

    public String getBaseDir() {
        return baseDir;
    }

    public void setBaseDir(String baseDir) {
        this.baseDir = baseDir;
    }
}
