package backtest.execution;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Set;

/**
 * 파이썬 집행기(quant-us) 호출기.
 *
 * <h2>호출은 한 방향이다 — 자바 → 파이썬</h2>
 *
 * <p>파이썬은 자바를 부르지 않는다. 그래서 집행기는 자바 없이도 혼자 돈다. 자바가
 * 꺼져 있다고 자동매매가 멈추면 안 되기 때문이다 — 저쪽 대시보드가 <b>안전 콘솔</b>로
 * 계속 살아 있어야 한다.
 *
 * <h2>★ 허용 목록에 있는 경로만 나간다</h2>
 *
 * <p>{@link #READ_ALLOWED}/{@link #WRITE_ALLOWED} 에 없으면 <b>네트워크를 타기 전에</b>
 * 거부한다. 파이썬 쪽 {@code POST_ROUTES} 와 같은 취지이고, <b>이 두 상수가 곧 "자바가
 * 집행기에 무엇을 시킬 수 있는가"의 답</b>이다. 화면을 아무리 고쳐도 여기 없는 것은 못 한다.
 *
 * <h2>쓰기를 연 이유 (2026-08-14)</h2>
 *
 * <p>처음에는 {@code /api/presets/import-backtest} 하나만 열어 두고, 자동매매 시작은
 * 집행기 화면에서만 하도록 했다. 그 판단의 근거는 "승인 창구가 둘이면 안 된다"였는데,
 * 실제 위험은 <b>자바가 자기 KIS 클라이언트로 주문을 내는 것</b>이었고 그건 이미 내렸다
 * ({@code kis.trading.retired}).
 *
 * <p>자바가 파이썬 API 를 대신 부르는 지금 구조에서는 <b>주문 경로가 여전히 하나</b>이고
 * 게이트 8개·킬스위치·리스크 한도가 전부 파이썬 서버에서 걸린다. 화면이 둘이어도 관문은
 * 하나다. 그래서 집행 콘솔을 자바 화면에 두기로 하고 목록을 넓혔다.
 *
 * <p><b>넓힌 것은 목록이지 게이트가 아니다.</b> 여기에 경로를 더할 때는 그 경로가 파이썬
 * 쪽에서 무엇으로 막히는지 먼저 확인할 것 — 막는 것이 없다면 더하면 안 된다.
 */
@Component
public class PythonExecutorClient {

    private static final Logger log = LoggerFactory.getLogger(PythonExecutorClient.class);

    /**
     * 자바가 부를 수 있는 <b>조회</b> 경로. 계좌가 보이는 것들이라 목록을 둔다 —
     * 열려 있는 프록시가 되면 자바 화면이 집행기의 아무 경로나 부를 수 있게 된다.
     */
    static final Set<String> READ_ALLOWED = Set.of(
            "/api/health",          // 집행기 생존 + 게이트
            "/api/overview",        // 게이트·시장 상태·유효 설정
            "/api/session",         // 돌고 있는 세션 (재시작 횟수 포함)
            "/api/account",         // ★ KIS 호출 — 느리다
            "/api/portfolio",       // 보유 종목
            "/api/orders",          // 미체결/UNKNOWN
            "/api/fills",           // 체결 기록
            "/api/groups",          // 자동매매 그룹
            "/api/presets",         // 전략 프리셋
            "/api/strategies",      // 내장 전략
            "/api/rules/meta",      // 규칙 빌더 메타
            "/api/data",            // 저장된 봉 현황
            "/api/exchanges",       // 심볼 → 거래소 매핑
            "/api/universe",
            "/api/symbols/search",
            "/api/chart",
            "/api/reports");

    /**
     * ★ 자바가 보낼 수 있는 <b>쓰기</b> 경로.
     *
     * <p>파이썬 {@code POST_ROUTES} 와 같은 목록이다 — 자바 화면이 집행 콘솔이 되었으므로
     * 저쪽이 받는 것은 여기서도 받는다. <b>다만 게이트는 전부 파이썬 서버에 있다:</b>
     * 주문은 {@code trading.py} 의 게이트를, 그룹 시작은 {@code groups.check_runnable} 의
     * 게이트 8개를 통과해야 하며, 화면에서 끌 수 없다.
     *
     * <p>여기 없는 경로(예: 존재하지 않는 임의 경로)는 네트워크를 타기 전에 거부된다.
     */
    static final Set<String> WRITE_ALLOWED = Set.of(
            "/api/presets/import-backtest",  // 검증 기록 등록 (AI 데스크·집행 탭)
            "/api/presets/create",
            "/api/presets/delete",
            "/api/groups/save",
            "/api/groups/delete",
            "/api/groups/check",             // 게이트 확인만 — 세션을 띄우지 않는다
            "/api/groups/start",             // ★ 자동매매 시작 (게이트 8개는 서버가 강제)
            "/api/groups/stop",
            "/api/order/preview",            // 주문을 내지 않고 게이트만 확인
            "/api/order/submit",             // ★ 실제 주문 (게이트는 trading.py 가 강제)
            "/api/symbols/add",
            "/api/data/sync");

    private final ExecutorProperties props;
    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient http;

    public PythonExecutorClient(ExecutorProperties props) {
        this.props = props;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(Math.max(1000, props.getTimeoutMs())))
                // 리다이렉트를 따라가지 않는다. 루프백의 집행기가 리다이렉트를 줄 일이
                // 없고, 따라가면 토큰이 붙은 요청이 엉뚱한 곳으로 갈 수 있다.
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    /** 집행 기능이 켜져 있는가. 꺼져 있으면 화면이 아예 탭을 감춘다. */
    public boolean isEnabled() {
        return props.isEnabled();
    }

    public String baseUrl() {
        return props.baseUrl();
    }

    /**
     * GET. 집행기 응답을 <b>해석하지 않고</b> 그대로 올린다.
     *
     * <p>쿼리스트링이 붙어 있어도 된다 — 허용 목록은 {@code ?} 앞부분으로만 본다.
     *
     * @throws IllegalArgumentException 허용 목록 밖의 경로일 때 (배선 실수)
     */
    public JsonNode get(String path) {
        String base = pathOnly(path);
        if (!READ_ALLOWED.contains(base)) {
            throw new IllegalArgumentException(
                    "자바가 부를 수 없는 조회 경로다: " + base
                            + " — PythonExecutorClient.READ_ALLOWED 에 있는 것만 부를 수 있다.");
        }
        return send(HttpRequest.newBuilder(uri(path)).GET(), path);
    }

    /**
     * POST. {@link #WRITE_ALLOWED} 밖이면 네트워크를 타기 전에 거부한다.
     *
     * @throws IllegalArgumentException 허용 목록 밖의 경로일 때 (배선 실수)
     */
    public JsonNode post(String path, Object body) {
        if (!WRITE_ALLOWED.contains(pathOnly(path))) {
            throw new IllegalArgumentException(
                    "자바가 보낼 수 없는 쓰기 경로다: " + path
                            + " — 집행기에 대한 쓰기는 PythonExecutorClient.WRITE_ALLOWED 에 있는 것뿐이다.");
        }
        String json;
        try {
            json = mapper.writeValueAsString(body);
        } catch (IOException e) {
            throw new ExecutorException.Unavailable("요청 본문을 만들지 못했다: " + e.getMessage(), e);
        }
        return send(HttpRequest.newBuilder(uri(path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json)), path);
    }

    // ---------------------------------------------------------------- 내부

    private URI uri(String path) {
        return URI.create(props.baseUrl() + path);
    }

    /** 허용 목록은 쿼리스트링을 뺀 경로로 본다 (`/api/fills?symbol=AAPL` → `/api/fills`). */
    private static String pathOnly(String path) {
        if (path == null) return "";
        int q = path.indexOf('?');
        return q < 0 ? path : path.substring(0, q);
    }

    private JsonNode send(HttpRequest.Builder builder, String path) {
        if (!props.isEnabled()) {
            throw new ExecutorException.Unavailable(
                    "집행기 연동이 꺼져 있다 (qus.executor.enabled=false)", null);
        }
        builder.timeout(Duration.ofMillis(Math.max(1000, props.getTimeoutMs())));
        if (props.hasToken()) {
            builder.header("Authorization", "Bearer " + props.getToken());
        }

        HttpResponse<String> res;
        try {
            res = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new ExecutorException.Unavailable(
                    "집행기에 닿지 못했다 (" + props.baseUrl() + path + "). "
                            + "파이썬 대시보드가 떠 있는지 확인할 것: uv run python -m qus.cli web", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ExecutorException.Unavailable("집행기 호출이 중단됐다", e);
        }

        if (res.statusCode() == 401) {
            // 흔한 실수라 따로 짚어 준다. 양쪽 값이 다르면 아무 설명 없이 401 만 온다.
            throw new ExecutorException.Rejected(401,
                    "집행기가 인증을 거부했다. QUS_EXECUTOR_TOKEN 과 집행기의 QUS_API_TOKEN 이 "
                            + "같은 값인지 확인할 것", res.body());
        }
        if (res.statusCode() / 100 != 2) {
            // ★ 저쪽 문구를 그대로 올린다. 자바가 다시 쓰면 원인이 흐려진다.
            throw new ExecutorException.Rejected(res.statusCode(), messageOf(res.body()), res.body());
        }

        try {
            return mapper.readTree(res.body());
        } catch (IOException e) {
            throw new ExecutorException.Unavailable(
                    "집행기 응답이 JSON 이 아니다. " + props.baseUrl()
                            + " 가 정말 집행기인지 확인할 것 (다른 로컬 서버일 수 있다)", e);
        }
    }

    /** 파이썬은 실패를 {@code {"error": "..."}} 로 준다. 없으면 본문을 잘라서 쓴다. */
    private String messageOf(String body) {
        try {
            JsonNode node = mapper.readTree(body);
            if (node != null && node.hasNonNull("error")) {
                return node.get("error").asText();
            }
        } catch (IOException ignored) {
            log.debug("집행기 오류 본문이 JSON 이 아니다");
        }
        return body == null || body.isBlank() ? "집행기가 거부했다" : body.substring(0, Math.min(500, body.length()));
    }
}
