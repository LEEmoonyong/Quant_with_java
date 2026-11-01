package backtest.execution;

import backtest.api.dto.BacktestResponseDto;
import backtest.api.dto.SingleMarketBacktestRequestDto;
import backtest.api.dto.StrategyParamsDto;
import backtest.api.export.PythonRuleExporter;
import backtest.api.service.BacktestApiService;
import backtest.api.service.UserStrategyService;
import backtest.builder.UserStrategyDefinition;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * B1 — 자바에서 고른 전략을 <b>파이썬 집행기로 넘긴다</b>.
 *
 * <h2>옮겨 적는 단계가 없다</h2>
 *
 * <p>원래 흐름은 "자바에서 규칙 JSON 을 복사 → 파이썬 화면에 붙여넣기 → 성적을 손으로
 * 입력"이었다. 붙여넣기는 오타가 없지만 <b>성적 입력은 손으로 치는 자리</b>였다.
 * 여기서는 둘 다 사라진다.
 *
 * <h2>★ 숫자는 브라우저에서 오지 않는다</h2>
 *
 * <p>화면이 이미 백테스트 결과를 들고 있어도 그것을 받지 않는다. <b>이 서비스가
 * 백테스트를 직접 다시 돌려</b> 그 결과를 보낸다. 게이트 5가 지키려는 것이
 * "그 성적이 정말 자바 엔진에서 나왔는가" 인데, 화면이 준 숫자를 그대로 실으면
 * 개발자 도구로 고친 값도 "자바 검증됨"이 된다.
 *
 * <h2>단위 — 여기가 가장 조용히 틀리는 자리다</h2>
 *
 * <ul>
 *   <li>자바 {@code totalReturn}/{@code winRate}/{@code maxDrawdown} 은 <b>이미 퍼센트</b>다
 *       ({@code PerformanceMetrics} 가 {@code * 100.0} 을 해서 담는다).
 *   <li>★ 자바 {@code maxDrawdown} 은 <b>양수 크기</b>다({@code (peak-equity)/peak*100}).
 *       파이썬은 화면에 보이는 대로 <b>음수</b>를 기대한다. 그대로 보내면 -8.5% 낙폭이
 *       +8.5% 로 저장되고, 아무 경고 없이 통과한다. 그래서 부호를 뒤집어 보낸다.
 *   <li>샤프가 NaN/무한이면 <b>아예 빼고</b> 보낸다. 파이썬은 숫자가 아닌 값을 거부하는데,
 *       체결이 적으면 자바가 그런 값을 낼 수 있다. 선택 필드라 없어도 된다.
 * </ul>
 */
@Service
public class ExecutionPushService {

    private static final Logger log = LoggerFactory.getLogger(ExecutionPushService.class);

    /** 파이썬 프리셋에 붙는 기본 손절. 티커 설정에서 다시 정할 수 있다. */
    private static final String DEFAULT_STOP_PCT = "0.05";

    private final UserStrategyService userStrategyService;
    private final BacktestApiService backtestApiService;
    private final PythonExecutorClient executor;

    public ExecutionPushService(UserStrategyService userStrategyService,
                                BacktestApiService backtestApiService,
                                PythonExecutorClient executor) {
        this.userStrategyService = userStrategyService;
        this.backtestApiService = backtestApiService;
        this.executor = executor;
    }

    /**
     * 전략을 백테스트해서 그 결과와 함께 집행기로 보낸다.
     *
     * @return 집행기 응답 + 사용자가 <b>아직 손으로 옮겨야 하는 것</b>(보호 청산·주의사항)
     */
    public PushResult push(PushRequest request) {
        String strategyId = require(request.strategyId(), "strategyId");
        String symbol = require(request.symbol(), "symbol").trim().toUpperCase();
        String interval = require(request.interval(), "interval");
        String startDate = require(request.startDate(), "startDate");
        String endDate = require(request.endDate(), "endDate");

        // ★ 파이썬이 모르는 주기면 백테스트를 돌리기 **전에** 멈춘다.
        //    다 돌린 뒤 거절하면 몇 분을 버리게 된다.
        String pythonTimeframe = TimeframeBridge.toPython(interval);

        UserStrategyDefinition def = userStrategyService.getById(strategyId)
                .orElseThrow(() -> new IllegalArgumentException("전략을 찾을 수 없다: " + strategyId));

        // 못 옮기는 규칙이 있으면 CannotExport 가 올라온다. 조용히 빼지 않는다.
        PythonRuleExporter.Result exported = PythonRuleExporter.export(def);

        BacktestResponseDto result = runBacktest(strategyId, symbol, interval, startDate, endDate);
        int bars = barsOf(result);
        rejectIfNotEvidence(bars, result.tradeCount());

        String presetName = presetName(request, def);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("preset", presetName);
        payload.put("label", def.name());
        payload.put("timeframe", pythonTimeframe);
        payload.put("rules", exported.rules());
        payload.put("stop_pct", DEFAULT_STOP_PCT);
        payload.put("symbol", symbol);
        payload.put("bars", bars);
        payload.put("fills", result.tradeCount());
        payload.put("total_return_pct", result.totalReturn());
        // ★ 부호를 뒤집는다. 위 docstring 의 "단위" 절 참고.
        payload.put("max_drawdown_pct", -Math.abs(result.maxDrawdown()));
        payload.put("win_rate_pct", result.winRate());
        if (isFinite(result.sharpeRatio())) {
            payload.put("sharpe", result.sharpeRatio());
        }
        payload.put("start", startDate);
        payload.put("end", endDate);
        payload.put("note", note(request, strategyId, interval));

        JsonNode response = executor.post("/api/presets/import-backtest", payload);
        log.warn("전략을 집행기로 보냈다: preset={} symbol={} bars={} fills={} rulesMatched={}",
                presetName, symbol, bars, result.tradeCount(), response.path("rules_matched").asText("?"));

        return new PushResult(
                presetName,
                response,
                exported.protectiveExits(),
                exported.notes(),
                new Metrics(result.totalReturn(), -Math.abs(result.maxDrawdown()),
                        result.winRate(), result.sharpeRatio(), bars, result.tradeCount()));
    }

    // ---------------------------------------------------------------- 내부

    private BacktestResponseDto runBacktest(String strategyId, String symbol, String interval,
                                            String startDate, String endDate) {
        // 사용자 전략은 BUILDER 로 돌린다 (BacktestApiService 가 strategyId 로 정의를 찾는다).
        StrategyParamsDto strategy = new StrategyParamsDto("BUILDER", Map.of("strategyId", strategyId));
        return backtestApiService.runSingleMarketBacktest(new SingleMarketBacktestRequestDto(
                strategy, null, symbol, interval, startDate, endDate));
    }

    /**
     * 실제로 사고팔지 않은 결과는 검증이 아니다.
     *
     * <p>파이썬도 같은 것을 막는다. 여기서 먼저 막는 이유는 <b>문구 때문</b>이다 —
     * 자바 화면에서 누른 사람은 자바의 말로 이유를 들어야 한다.
     */
    private void rejectIfNotEvidence(int bars, int fills) {
        if (fills <= 0) {
            throw new IllegalArgumentException(
                    "체결이 한 건도 없는 백테스트다 (" + bars + "봉, 0체결). 집행기가 검증으로 인정하지 않는다 — "
                            + "진입 조건이 실제로 참이 되는지, 진입과 청산이 같은 조건은 아닌지 확인할 것.");
        }
        if (bars <= 0) {
            throw new IllegalArgumentException(
                    "봉을 한 개도 읽지 못했다. 종목·기간·주기를 확인할 것.");
        }
    }

    /** 봉 수는 시장 컨텍스트에 있다. 없으면 자산곡선 길이로 대신한다. */
    private int barsOf(BacktestResponseDto result) {
        if (result.marketContext() != null && result.marketContext().loadedBarCount() > 0) {
            return result.marketContext().loadedBarCount();
        }
        return result.equityCurve() != null ? result.equityCurve().size() : 0;
    }

    /**
     * 프리셋 이름. 안 주면 전략 이름에서 만든다.
     *
     * <p><b>★ 규칙은 집행기가 정한다</b> — 저쪽 {@code qus.presets.validate_name} 이
     * {@code [a-z0-9][a-z0-9_-]{0,63}} 만 받는다. 파일명이 되기 때문이다.
     *
     * <p>그래서 <b>한글이 남으면 안 된다.</b> 전략 이름이 "테스트 전략" 처럼 한글이면
     * 여기서 만들 수 없고, 사용자가 프리셋 이름을 직접 정해야 한다. 한글 이름은
     * {@code label} 로 넘어가므로 화면에서는 그대로 보인다.
     *
     * <p>이 자리는 실제로 틀렸던 곳이다 — 처음엔 한글을 남겨 두었고, 집행기가
     * "프리셋 이름은 영문 소문자·숫자만" 이라며 거부했다. 두 저장소가 따로 돌아
     * 자바 테스트만으로는 잡히지 않았다 (집행기 쪽 계약 테스트가 잡았다).
     */
    private String presetName(PushRequest request, UserStrategyDefinition def) {
        String given = request.presetName();
        boolean explicit = given != null && !given.isBlank();
        String raw = explicit ? given : def.name();
        String slug = raw.trim().toLowerCase()
                .replaceAll("[^a-z0-9_-]+", "-")   // 한글·공백·기호는 전부 하이픈
                .replaceAll("-{2,}", "-")
                .replaceAll("^-+|-+$", "");
        // 집행기는 첫 글자가 영숫자여야 한다. `_foo` 같은 것이 남으면 저쪽에서 거부된다.
        while (!slug.isEmpty() && !Character.isLetterOrDigit(slug.charAt(0))) {
            slug = slug.substring(1);
        }
        if (slug.length() > 64) {
            slug = slug.substring(0, 64).replaceAll("-+$", "");
        }
        if (slug.isBlank()) {
            throw new IllegalArgumentException(
                    "전략 이름 \"" + raw + "\" 으로는 프리셋 이름을 만들 수 없다. "
                            + "집행기는 파일명이 되는 이름이라 영문 소문자·숫자·`-`·`_` 만 받는다 "
                            + "(한글 이름은 label 로 그대로 넘어가 화면에 보인다). "
                            + "프리셋 이름을 직접 정할 것.");
        }
        return slug;
    }

    private String note(PushRequest request, String strategyId, String interval) {
        String given = request.note();
        String base = "자바 전략 " + strategyId + " (" + interval + ") 에서 자동 전송";
        return (given == null || given.isBlank()) ? base : base + " — " + given;
    }

    private static boolean isFinite(double v) {
        return !Double.isNaN(v) && !Double.isInfinite(v);
    }

    private static String require(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " 는 필수다");
        }
        return value;
    }

    // ---------------------------------------------------------------- 입출력

    /** 화면이 주는 것. <b>성적은 여기 없다</b> — 이 서비스가 직접 돌려서 만든다. */
    public record PushRequest(
            String strategyId,
            String symbol,
            String interval,
            String startDate,
            String endDate,
            String presetName,
            String note
    ) {}

    /** 집행기가 계산한 성적 (자바가 보낸 것과 같은 값. 화면이 확인용으로 쓴다). */
    public record Metrics(
            double totalReturnPct,
            double maxDrawdownPct,
            double winRatePct,
            double sharpeRatio,
            int bars,
            int fills
    ) {}

    /**
     * @param protectiveExits ★ <b>아직 사람이 해야 하는 일.</b> 손절·익절·트레일링은 파이썬에서
     *                        규칙이 아니라 티커 설정이라 이 경로로 넘어가지 않는다.
     */
    public record PushResult(
            String preset,
            JsonNode executor,
            List<PythonRuleExporter.ProtectiveExit> protectiveExits,
            List<String> notes,
            Metrics metrics
    ) {}
}
