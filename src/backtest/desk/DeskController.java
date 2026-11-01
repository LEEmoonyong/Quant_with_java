package backtest.desk;

import backtest.execution.ExecutorException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * AI 데스크 REST API — {@code /api/desk/**}.
 *
 * <h2>경로가 곧 결재선이다</h2>
 *
 * <pre>
 *   POST /api/desk/ideas              리서치가 아이디어를 만든다        (AI)
 *   POST /api/desk/ideas/{id}/risk    리스크 검토                      (AI)
 *   POST /api/desk/ideas/{id}/pm      PM 검토                          (AI)
 *   POST /api/desk/ideas/{id}/decide  ★ CIO 결재                       (사람)
 *   POST /api/desk/ideas/{id}/send    집행기로 전송                     (사람)
 * </pre>
 *
 * <h2>★ 결재와 전송이 다른 경로인 이유</h2>
 *
 * <p>"승인한다"와 "지금 집행기에 넣는다"는 다른 결정이다. 하나로 묶으면 승인 버튼이 곧
 * 실행 버튼이 되고, 승인해 두고 나중에 넣는 선택지가 사라진다. 두 번 누르게 하는 것이
 * 번거로움이 아니라 설계다.
 */
@RestController
@RequestMapping("/api/desk")
public class DeskController {

    private final DeskService desk;

    public DeskController(DeskService desk) {
        this.desk = desk;
    }

    /** 데스크를 쓸 수 있는가. 키가 없으면 화면이 그 사실을 먼저 알려야 한다. */
    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> status() {
        DeskProperties p = desk.properties();
        return ResponseEntity.ok(Map.of(
                "enabled", p.isEnabled(),
                "hasApiKey", p.hasApiKey(),
                "usable", p.isUsable(),
                "model", p.getModel(),
                "message", p.isUsable() ? "준비됨"
                        : !p.isEnabled() ? "데스크가 꺼져 있다 (desk.enabled=false)"
                        : "ANTHROPIC_API_KEY 가 없다. 환경변수로 넣을 것"));
    }

    @GetMapping("/ideas")
    public ResponseEntity<List<InvestmentIdea>> list() {
        return ResponseEntity.ok(desk.store().list());
    }

    @GetMapping("/ideas/{id}")
    public ResponseEntity<?> get(@PathVariable String id) {
        return desk.store().find(id)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    // ---------------------------------------------------------------- AI 단계

    /** 리서치 AI. {@code brief} 로 방향을 줄 수 있다(선택). */
    @PostMapping("/ideas")
    public ResponseEntity<?> research(@RequestBody(required = false) Map<String, String> body) {
        return run(() -> desk.research(body == null ? null : body.get("brief")));
    }

    @PostMapping("/ideas/{id}/risk")
    public ResponseEntity<?> risk(@PathVariable String id) {
        return run(() -> desk.reviewRisk(id));
    }

    @PostMapping("/ideas/{id}/pm")
    public ResponseEntity<?> pm(@PathVariable String id) {
        return run(() -> desk.reviewPortfolio(id));
    }

    // ---------------------------------------------------------------- 사람 단계

    /**
     * ★ CIO 결재. <b>이 경로만 사람의 승인 단계를 만든다.</b>
     *
     * <p>에이전트가 부를 수 있는 경로가 아니다 — 위쪽 AI 엔드포인트는 전부
     * {@link DeskService} 의 에이전트 메서드로 가고, 그쪽은 {@link DeskActor#CIO} 를
     * 넘기지 않는다.
     */
    @PostMapping("/ideas/{id}/decide")
    public ResponseEntity<?> decide(@PathVariable String id, @RequestBody Map<String, Object> body) {
        boolean approve = Boolean.TRUE.equals(body.get("approve"));
        String note = body.get("note") == null ? null : String.valueOf(body.get("note"));
        return run(() -> desk.cioDecision(id, approve, note));
    }

    /** 승인된 아이디어를 집행기로. 주문은 나가지 않는다. */
    @PostMapping("/ideas/{id}/send")
    public ResponseEntity<?> send(@PathVariable String id) {
        return run(() -> desk.sendToExecutor(id));
    }

    // ---------------------------------------------------------------- 내부

    /** 데스크의 실패는 대부분 사람이 읽고 고칠 수 있는 것이다. 문구를 그대로 올린다. */
    private ResponseEntity<?> run(java.util.function.Supplier<InvestmentIdea> action) {
        try {
            return ResponseEntity.ok(action.get());
        } catch (ClaudeAgentRunner.AgentFailed e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("message", e.getMessage()));
        } catch (StageTransitions.IllegalTransition e) {
            // 결재선을 건너뛰려 한 것이다. 409 로 알린다 — 요청이 틀린 게 아니라 상태가 안 맞는다.
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", e.getMessage()));
        } catch (ExecutorException.Unavailable e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("message", e.getMessage()));
        } catch (ExecutorException.Rejected e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (IllegalStateException | IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }
}
