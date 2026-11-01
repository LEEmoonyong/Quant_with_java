package backtest.execution;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 집행(파이썬) 연동 REST API — {@code /api/execution/**}.
 *
 * <h2>브라우저는 집행기를 직접 부르지 않는다</h2>
 *
 * <p>React → 자바 → 파이썬 순서다. 자바가 서버에서 대신 부르므로:
 *
 * <ul>
 *   <li>집행기에 CORS 를 열 필요가 없다 — 브라우저가 저쪽 출처에 요청하지 않는다.
 *   <li>집행기 토큰이 <b>브라우저로 내려가지 않는다</b>. 서버 환경변수에만 있다.
 * </ul>
 *
 * <h2>읽기는 넓고, 쓰기는 하나뿐이다</h2>
 *
 * <p>조회는 집행기 응답을 <b>해석하지 않고 그대로</b> 흘려 보낸다. 자바가 저쪽 스키마를
 * 다시 선언하면 파이썬이 필드를 하나 고칠 때마다 여기가 조용히 낡는다.
 *
 * <p>쓰기는 {@code /push} 하나이며 주문을 내지 않는다. <b>자동매매 시작·중지는 여기
 * 없다</b> — 최종 승인은 사람이 집행기 화면에서 한 번만 한다 (D-021).
 */
@RestController
@RequestMapping("/api/execution")
public class ExecutionController {

    private static final Logger log = LoggerFactory.getLogger(ExecutionController.class);

    private final PythonExecutorClient executor;
    private final ExecutionPushService pushService;

    public ExecutionController(PythonExecutorClient executor, ExecutionPushService pushService) {
        this.executor = executor;
        this.pushService = pushService;
    }

    // ---------------------------------------------------------------- 상태 (B2)

    /**
     * 집행기가 살아 있는가. <b>닿지 못해도 200 을 준다</b> — "꺼져 있음"은 화면이
     * 그려야 할 정상 상태이지 자바의 오류가 아니다.
     */
    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        if (!executor.isEnabled()) {
            return ResponseEntity.ok(Map.of(
                    "reachable", false,
                    "enabled", false,
                    "message", "집행기 연동이 꺼져 있다 (qus.executor.enabled=false)"));
        }
        try {
            JsonNode body = executor.get("/api/health");
            return ResponseEntity.ok(Map.of(
                    "reachable", true,
                    "enabled", true,
                    "url", executor.baseUrl(),
                    "status", body));
        } catch (ExecutorException e) {
            log.debug("집행기 상태 확인 실패: {}", e.getMessage());
            return ResponseEntity.ok(Map.of(
                    "reachable", false,
                    "enabled", true,
                    "url", executor.baseUrl(),
                    "message", e.getMessage()));
        }
    }

    @GetMapping("/session")
    public ResponseEntity<?> session() {
        return proxy("/api/session");
    }

    @GetMapping("/presets")
    public ResponseEntity<?> presets() {
        return proxy("/api/presets");
    }

    @GetMapping("/groups")
    public ResponseEntity<?> groups() {
        return proxy("/api/groups");
    }

    @GetMapping("/orders")
    public ResponseEntity<?> orders() {
        return proxy("/api/orders");
    }

    @GetMapping("/portfolio")
    public ResponseEntity<?> portfolio() {
        return proxy("/api/portfolio");
    }

    /** 계좌 조회는 집행기가 KIS 를 부른다 — 느릴 수 있고 화면이 그렇게 알려야 한다. */
    @GetMapping("/account")
    public ResponseEntity<?> account(@RequestParam(required = false) String env) {
        return proxy(env == null || env.isBlank() ? "/api/account" : "/api/account?env=" + env);
    }

    // ---------------------------------------------------------------- 집행 콘솔 프록시

    /**
     * {@code GET /api/execution/read/{집행기 경로}} — 조회를 그대로 넘긴다.
     *
     * <p>집행 콘솔이 화면 하나에 여러 자료를 그려야 해서, 경로마다 메서드를 만드는 대신
     * 한 통로로 넘긴다. <b>게이트는 {@link PythonExecutorClient#READ_ALLOWED} 하나</b>이므로
     * "자바가 무엇을 부를 수 있나"는 그 상수만 읽으면 답이 나온다 — 열린 프록시가 아니다.
     *
     * <pre>
     * GET /api/execution/read/session             ==&gt; 집행기 GET /api/session
     * GET /api/execution/read/fills?symbol=AAPL   ==&gt; 집행기 GET /api/fills?symbol=AAPL
     * </pre>
     */
    @GetMapping("/read/**")
    public ResponseEntity<?> read(HttpServletRequest request) {
        return proxy(executorPath(request, "/read/"));
    }

    /**
     * {@code POST /api/execution/write/{집행기 경로}} — 쓰기를 그대로 넘긴다.
     *
     * <p>★ 주문과 자동매매 시작이 이 통로로 간다. <b>게이트는 전부 집행기(파이썬) 서버에
     * 있다</b> — 주문은 `trading.py`, 그룹 시작은 `groups.check_runnable` 의 게이트 8개.
     * 이 화면에서 끌 수 있는 것이 아니다.
     */
    @PostMapping("/write/**")
    public ResponseEntity<?> write(HttpServletRequest request,
                                   @RequestBody(required = false) Object body) {
        String path = executorPath(request, "/write/");
        try {
            JsonNode out = executor.post(path, body == null ? Map.of() : body);
            // 매매를 시작할 수 있는 것들은 남긴다 — 나중에 "어느 화면에서 눌렀나"를 묻게 된다.
            if (path.startsWith("/api/order/") || path.startsWith("/api/groups/start")) {
                log.warn("[집행 콘솔] 자바 화면에서 {} 호출", path);
            }
            return ResponseEntity.ok(out);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (ExecutorException.Rejected e) {
            // 집행기가 거부했다(게이트 불통과 등). 저쪽 문구가 그대로 사람이 읽을 안내다.
            return ResponseEntity.badRequest().body(Map.of(
                    "message", e.getMessage(), "executorStatus", e.status()));
        } catch (ExecutorException.Unavailable e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("message", e.getMessage()));
        }
    }

    /** `/api/execution/read/foo?x=1` → `/api/foo?x=1`. */
    private String executorPath(HttpServletRequest request, String prefix) {
        String uri = request.getRequestURI();
        int at = uri.indexOf(prefix);
        String rest = at < 0 ? "" : uri.substring(at + prefix.length());
        String query = request.getQueryString();
        return "/api/" + rest + (query == null || query.isBlank() ? "" : "?" + query);
    }

    // ---------------------------------------------------------------- 전송 (B1)

    /**
     * POST /api/execution/push — 전략을 백테스트해서 집행기 프리셋으로 만든다.
     *
     * <p>주문을 내지 않는다. 다만 이 호출이 성공하면 그 프리셋은 <b>자동매매에 들어갈
     * 자격</b>(게이트 5)을 얻는다. 실제로 돌리는 것은 사람이 집행기 화면에서 한다.
     */
    @PostMapping("/push")
    public ResponseEntity<?> push(@RequestBody ExecutionPushService.PushRequest request) {
        try {
            return ResponseEntity.ok(pushService.push(request));
        } catch (IllegalArgumentException e) {
            // 입력이 틀렸거나 검증으로 인정할 수 없는 결과다. 문구가 곧 안내다.
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (backtest.api.export.PythonRuleExporter.CannotExport e) {
            return ResponseEntity.badRequest().body(Map.of(
                    "message", "이 전략은 집행기 규칙으로 옮길 수 없다.",
                    "reasons", e.reasons()));
        } catch (ExecutorException.Rejected e) {
            // ★ 집행기가 거부한 것이다. 저쪽 문구를 그대로 올린다 — 규칙 대조 실패가
            //    여기로 온다("자바 규칙과 다르다").
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of(
                    "message", e.getMessage(),
                    "executorStatus", e.status()));
        } catch (ExecutorException.Unavailable e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                    "message", e.getMessage()));
        }
    }

    // ---------------------------------------------------------------- 내부

    private ResponseEntity<?> proxy(String path) {
        try {
            return ResponseEntity.ok(executor.get(path));
        } catch (ExecutorException.Rejected e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of(
                    "message", e.getMessage(), "executorStatus", e.status()));
        } catch (ExecutorException.Unavailable e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                    "message", e.getMessage()));
        }
    }
}
