package backtest.api.job;

import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * SSE를 통한 진행률 푸시 서비스.
 */
@Service
public class ProgressPushService {

    private static final long SSE_TIMEOUT_MS = 60_000;

    private final Map<String, SseEmitter> emitters = new ConcurrentHashMap<>();

    /**
     * jobId에 대한 SSE 구독 등록.
     */
    public SseEmitter subscribe(String jobId) {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        emitter.onCompletion(() -> emitters.remove(jobId));
        emitter.onTimeout(() -> emitters.remove(jobId));
        emitters.put(jobId, emitter);
        return emitter;
    }

    /**
     * 진행률 이벤트 전송.
     */
    public void pushProgress(String jobId, int progress, BacktestJobStatus status) {
        SseEmitter emitter = emitters.get(jobId);
        if (emitter == null) return;
        try {
            emitter.send(SseEmitter.event()
                    .name("progress")
                    .data(new ProgressEvent(jobId, progress, status.name())));
        } catch (IOException e) {
            emitters.remove(jobId);
        }
    }

    /**
     * 완료/실패 시 구독자에게 최종 이벤트 전송 후 해제.
     */
    public void pushComplete(String jobId, BacktestJobStatus status) {
        SseEmitter emitter = emitters.remove(jobId);
        if (emitter == null) return;
        try {
            emitter.send(SseEmitter.event()
                    .name("complete")
                    .data(new ProgressEvent(jobId, 100, status.name())));
            emitter.complete();
        } catch (IOException e) {
            emitter.completeWithError(e);
        }
    }

    public record ProgressEvent(String jobId, int progress, String status) {}
}
