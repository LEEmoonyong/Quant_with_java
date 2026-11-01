package backtest.api.job;

import backtest.api.dto.*;
import backtest.api.dto.EventDrivenBacktestRequestDto;
import backtest.api.dto.EventDrivenBacktestResponseDto;
import backtest.api.service.BacktestApiService;
import backtest.api.service.StrategyFactory;
import backtest.api.service.UserStrategyService;
import backtest.engine.*;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/**
 * 백테스트 작업 비동기 실행 및 상태 관리.
 */
@Service
public class BacktestJobService {

    private final JobRepository jobRepository;
    private final ProgressPushService progressPush;
    private final BacktestApiService backtestApiService;
    private final UserStrategyService userStrategyService;

    public BacktestJobService(JobRepository jobRepository, ProgressPushService progressPush,
                              BacktestApiService backtestApiService, UserStrategyService userStrategyService) {
        this.jobRepository = jobRepository;
        this.progressPush = progressPush;
        this.backtestApiService = backtestApiService;
        this.userStrategyService = userStrategyService;
    }

    /**
     * 단일 백테스트 제출. jobId 반환.
     */
    public String submitBacktest(BacktestRequestDto request) {
        String jobId = UUID.randomUUID().toString();
        JobMetadata meta = JobMetadata.pending(jobId, BacktestJobType.SINGLE);
        jobRepository.save(meta, null);
        runBacktestAsync(jobId, request);
        return jobId;
    }

    /**
     * 전략 비교 제출. jobId 반환. 작업 큐에 적재.
     */
    public String submitCompare(BacktestCompareRequestDto request) {
        String jobId = UUID.randomUUID().toString();
        JobMetadata meta = JobMetadata.pending(jobId, BacktestJobType.COMPARE);
        jobRepository.save(meta, null);
        runCompareAsync(jobId, request);
        return jobId;
    }

    @Async("backtestExecutor")
    public void runBacktestAsync(String jobId, BacktestRequestDto request) {
        if (!transitionToRunning(jobId)) return;
        try {
            progressPush.pushProgress(jobId, 10, BacktestJobStatus.RUNNING);

            Object result;
            if (request.useEventDriven()) {
                EventDrivenBacktestRequestDto evtReq = new EventDrivenBacktestRequestDto(request, request.useDebugLog());
                EventDrivenBacktestResponseDto evtRes = backtestApiService.runEventDrivenBacktest(evtReq);
                result = evtRes;
            } else {
                result = backtestApiService.runBacktest(request);
            }

            completeJob(jobId, result);
            progressPush.pushComplete(jobId, BacktestJobStatus.COMPLETED);
        } catch (Exception e) {
            failJob(jobId, e);
        }
    }

    @Async("compareExecutor")
    public void runCompareAsync(String jobId, BacktestCompareRequestDto request) {
        if (!transitionToRunning(jobId)) return;
        try {
            progressPush.pushProgress(jobId, 0, BacktestJobStatus.RUNNING);
            BacktestCompareResponseDto result = backtestApiService.runCompare(request);
            completeJob(jobId, result);
            progressPush.pushComplete(jobId, BacktestJobStatus.COMPLETED);
        } catch (Exception e) {
            failJob(jobId, e);
        }
    }

    private boolean transitionToRunning(String jobId) {
        try {
            updateJob(jobId, m -> {
                if (m.status() != BacktestJobStatus.PENDING) return m;
                return m.withStatus(BacktestJobStatus.RUNNING).withProgress(0);
            });
            return true;
        } catch (JobNotFoundException e) {
            return false;
        }
    }

    private void completeJob(String jobId, Object result) {
        updateJob(jobId, m -> m.withCompleted(null));
        JobRecord rec = jobRepository.getOrThrow(jobId);
        jobRepository.save(rec.metadata(), result);
    }

    private void failJob(String jobId, Exception e) {
        String errorLog = buildErrorLog(e);
        updateJob(jobId, m -> m.withFailed(errorLog));
        JobRecord rec = jobRepository.getOrThrow(jobId);
        jobRepository.save(rec.metadata(), null);
        progressPush.pushComplete(jobId, BacktestJobStatus.FAILED);
    }

    private String buildErrorLog(Exception e) {
        StringBuilder sb = new StringBuilder();
        sb.append(e.getClass().getName()).append(": ").append(e.getMessage()).append("\n");
        for (StackTraceElement el : e.getStackTrace()) {
            sb.append("    at ").append(el.toString()).append("\n");
        }
        if (e.getCause() != null) {
            sb.append("Caused by: ");
            sb.append(e.getCause().getClass().getName()).append(": ").append(e.getCause().getMessage()).append("\n");
        }
        return sb.toString();
    }

    private void updateJob(String jobId, java.util.function.UnaryOperator<JobMetadata> updater) {
        jobRepository.update(jobId, updater);
    }

    public BacktestJob getJob(String jobId) {
        return jobRepository.getOrThrow(jobId).toBacktestJob();
    }

}
