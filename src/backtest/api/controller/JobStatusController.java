package backtest.api.controller;

import backtest.api.dto.*;
import backtest.api.job.BacktestJob;
import backtest.api.job.BacktestJobStatus;
import backtest.api.job.JobNotFoundException;
import backtest.api.job.ProgressPushService;
import backtest.api.job.BacktestJobService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 백테스트 작업 비동기 API.
 * jobId 발급, 상태 조회, 진행률 SSE, 결과 조회, 실패 로그.
 */
@RestController
@RequestMapping("/api/jobs")
public class JobStatusController {

    private final BacktestJobService jobService;
    private final ProgressPushService progressPush;

    public JobStatusController(BacktestJobService jobService, ProgressPushService progressPush) {
        this.jobService = jobService;
        this.progressPush = progressPush;
    }

    /**
     * POST /api/jobs/backtest - 단일 백테스트 비동기 제출
     */
    @PostMapping("/backtest")
    public ResponseEntity<JobSubmitResponseDto> submitBacktest(@Valid @RequestBody BacktestRequestDto request) {
        String jobId = jobService.submitBacktest(request);
        return ResponseEntity.accepted().body(new JobSubmitResponseDto(jobId));
    }

    /**
     * POST /api/jobs/compare - 전략 비교 비동기 제출 (작업 큐)
     */
    @PostMapping("/compare")
    public ResponseEntity<JobSubmitResponseDto> submitCompare(@Valid @RequestBody BacktestCompareRequestDto request) {
        String jobId = jobService.submitCompare(request);
        return ResponseEntity.accepted().body(new JobSubmitResponseDto(jobId));
    }

    /**
     * GET /api/jobs/{jobId} - 실행 상태 조회
     */
    @GetMapping("/{jobId}")
    public ResponseEntity<JobStatusResponseDto> getStatus(@PathVariable String jobId) {
        BacktestJob job = jobService.getJob(jobId);
        return ResponseEntity.ok(JobStatusResponseDto.from(job));
    }

    /**
     * GET /api/jobs/{jobId}/progress - SSE 진행률 스트림
     */
    @GetMapping(value = "/{jobId}/progress", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamProgress(@PathVariable String jobId) {
        jobService.getJob(jobId);
        return progressPush.subscribe(jobId);
    }

    /**
     * GET /api/jobs/{jobId}/result - 결과 조회 (COMPLETED 시에만)
     */
    @GetMapping("/{jobId}/result")
    public ResponseEntity<?> getResult(@PathVariable String jobId) {
        BacktestJob job = jobService.getJob(jobId);
        if (job.status() != BacktestJobStatus.COMPLETED) {
            return ResponseEntity.status(409)
                    .body(new ErrorDetail("작업이 아직 완료되지 않았습니다. status=" + job.status()));
        }
        if (job.result() == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(job.result());
    }

    /**
     * GET /api/jobs/{jobId}/error - 실패 로그 반환
     */
    @GetMapping("/{jobId}/error")
    public ResponseEntity<ErrorDetail> getError(@PathVariable String jobId) {
        BacktestJob job = jobService.getJob(jobId);
        if (job.status() != BacktestJobStatus.FAILED || job.errorLog() == null) {
            return ResponseEntity.status(404)
                    .body(new ErrorDetail("실패 로그가 없습니다. status=" + job.status()));
        }
        return ResponseEntity.ok(new ErrorDetail(job.errorLog()));
    }

    public record ErrorDetail(String message) {}
}
