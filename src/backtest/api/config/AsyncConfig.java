package backtest.api.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

/**
 * 비동기 실행 설정. 백테스트 작업 큐 및 스레드 풀.
 */
@Configuration
@EnableAsync
public class AsyncConfig {

    /** 단일 백테스트용 스레드 풀 */
    @Bean(name = "backtestExecutor")
    public Executor backtestExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(8);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("backtest-");
        executor.initialize();
        return executor;
    }

    /** 전략 비교용 전용 스레드 풀 (큐 사용) */
    @Bean(name = "compareExecutor")
    public Executor compareExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(50);
        executor.setThreadNamePrefix("compare-");
        executor.initialize();
        return executor;
    }
}
