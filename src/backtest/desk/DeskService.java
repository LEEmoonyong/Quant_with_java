package backtest.desk;

import backtest.api.dto.BacktestResponseDto;
import backtest.api.dto.SingleMarketBacktestRequestDto;
import backtest.api.dto.StrategyParamsDto;
import backtest.api.service.BacktestApiService;
import backtest.api.service.UserStrategyService;
import backtest.builder.RuleCombineMode;
import backtest.builder.RuleDefinition;
import backtest.builder.UserStrategyDefinition;
import backtest.execution.ExecutionPushService;
import backtest.execution.ExecutorException;
import backtest.execution.PythonExecutorClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * AI 데스크 오케스트레이션 — 결재선을 실제로 굴리는 곳.
 *
 * <pre>
 *   리서치(AI)  →  리스크(AI)  →  PM(AI)  →  ★CIO(사람)  →  집행기
 *    아이디어      백테스트+판정   포트폴리오 적합성   최종 결정    자동매매 자격
 * </pre>
 *
 * <h2>★ 이 클래스가 지켜야 하는 한 가지</h2>
 *
 * <p><b>에이전트를 돌리는 메서드는 절대 {@link DeskActor#CIO} 를 넘기지 않는다.</b>
 * 사람의 결재 단계로 가는 전이는 {@link StageTransitions} 가 CIO 만 허용하므로, 이 규칙만
 * 지키면 프롬프트가 어떻게 조작되든 에이전트는 승인 단계에 닿지 못한다. 반대로 이 규칙을
 * 한 번 어기면 나머지 안전장치가 전부 의미를 잃는다.
 *
 * <h2>아이디어는 곧 전략이다</h2>
 *
 * <p>리서치가 아이디어를 만들 때 같은 id 로 {@link UserStrategyDefinition} 도 저장한다.
 * 그래야 리스크가 <b>실제로 백테스트</b>할 수 있고, 마지막에 {@link ExecutionPushService}
 * 가 그 전략을 그대로 집행기로 보낼 수 있다 — 아이디어와 실행되는 것이 갈리지 않는다.
 */
@Service
public class DeskService {

    private static final Logger log = LoggerFactory.getLogger(DeskService.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** 리스크 검토용 백테스트 기간. 짧으면 체결이 모자라 판정이 안 된다. */
    private static final int BACKTEST_YEARS = 3;

    private final IdeaStore store;
    private final ClaudeAgentRunner runner;
    private final UserStrategyService strategies;
    private final BacktestApiService backtests;
    private final PythonExecutorClient executor;
    private final ExecutionPushService push;
    private final DeskProperties props;

    public DeskService(IdeaStore store, ClaudeAgentRunner runner, UserStrategyService strategies,
                       BacktestApiService backtests, PythonExecutorClient executor,
                       ExecutionPushService push, DeskProperties props) {
        this.store = store;
        this.runner = runner;
        this.strategies = strategies;
        this.backtests = backtests;
        this.executor = executor;
        this.push = push;
        this.props = props;
    }

    // ================================================================ 1. 리서치

    /**
     * 리서치 AI 가 아이디어를 하나 만든다.
     *
     * @param brief 사람이 준 방향 ("반도체 모멘텀", "AAPL 을 봐 줘" 등). 비어 있어도 된다
     */
    public InvestmentIdea research(String brief) {
        String context = """
                # 요청

                %s

                # 오늘

                %s

                위 요청에 맞는 투자 아이디어를 하나 만들어라. 종목은 미국 상장 종목이어야 하고,
                티커를 정확히 써라.
                """.formatted(
                (brief == null || brief.isBlank()) ? "(방향 지정 없음 — 네가 좋다고 보는 것을 골라라)" : brief.trim(),
                LocalDate.now());

        JsonNode out = runner.run(DeskPrompts.RESEARCH, context, DeskSchemas.research());

        List<RuleDefinition> entry = DeskRules.parse(out.get("entryRules"), "진입");
        List<RuleDefinition> exit = DeskRules.parse(out.get("exitRules"), "청산");
        // ★ 집행기로 옮길 수 없는 규칙이면 여기서 끝낸다 (DeskRules 주석 참고).
        DeskRules.requireExecutable(entry, exit);

        String id = newId(out.path("symbol").asText(""));
        InvestmentIdea idea = new InvestmentIdea(
                id,
                out.path("title").asText(""),
                out.path("symbol").asText("").trim().toUpperCase(Locale.ROOT),
                out.path("thesis").asText(""),
                out.path("timeframe").asText("D1").trim().toUpperCase(Locale.ROOT),
                entry, exit,
                out.path("targetWeightPct").asDouble(),
                out.path("horizonDays").asInt(),
                out.path("stopLossPct").asDouble(),
                out.path("takeProfitPct").asDouble(),
                IdeaStage.DRAFT,
                List.of(DeskMemo.of(DeskActor.RESEARCH, DeskMemo.Verdict.ADVANCE,
                        out.path("title").asText(""), out.path("thesis").asText(""),
                        strings(out.get("concerns")))),
                null, null, null);
        idea.validate();

        // 같은 id 로 전략도 저장한다 — 리스크가 백테스트하고, 마지막에 집행기로 갈 대상이다.
        strategies.save(new UserStrategyDefinition(
                id, idea.title(), idea.thesis(),
                entry, RuleCombineMode.AND,
                exit, RuleCombineMode.AND,
                List.of(), RuleCombineMode.AND,
                idea.stopLossPct(), idea.takeProfitPct(), 0,
                null, null, null, null, null, null, 0L, 0L));

        log.info("[Desk] 리서치가 아이디어를 냈다: {} ({})", id, idea.symbol());
        return store.save(idea);
    }

    // ================================================================ 2. 리스크

    /** 리스크 AI 가 검토한다. <b>백테스트를 직접 돌려</b> 그 성적을 근거로 준다. */
    public InvestmentIdea reviewRisk(String id) {
        InvestmentIdea idea = store.get(id);
        requireStage(idea, IdeaStage.DRAFT, "리스크 검토");

        BacktestResponseDto result = tryBacktest(idea);
        JsonNode out = runner.run(DeskPrompts.RISK, riskContext(idea, result), DeskSchemas.risk());

        DeskMemo memo = memoOf(DeskActor.RISK, out);
        return applyVerdict(idea, memo, IdeaStage.RISK_REVIEWED, DeskActor.RISK);
    }

    // ================================================================ 3. PM

    /** PM AI 가 현재 포트폴리오와 맞춰 본다. 포트폴리오는 <b>집행기</b>에서 읽는다. */
    public InvestmentIdea reviewPortfolio(String id) {
        InvestmentIdea idea = store.get(id);
        requireStage(idea, IdeaStage.RISK_REVIEWED, "PM 검토");

        JsonNode out = runner.run(DeskPrompts.PORTFOLIO, portfolioContext(idea), DeskSchemas.portfolio());

        DeskMemo memo = memoOf(DeskActor.PM, out);
        return applyVerdict(idea, memo, IdeaStage.PM_APPROVED, DeskActor.PM);
    }

    // ================================================================ 4. CIO (사람)

    /**
     * ★ <b>사람의 최종 결정.</b> 이 메서드만 {@link DeskActor#CIO} 를 넘긴다.
     *
     * <p>컨트롤러의 사람 전용 경로에서만 불린다. 에이전트를 돌리는 어떤 경로도 여기로 오지 않는다.
     */
    public InvestmentIdea cioDecision(String id, boolean approve, String note) {
        InvestmentIdea idea = store.get(id);
        requireStage(idea, IdeaStage.PM_APPROVED, "CIO 결재");

        DeskMemo memo = DeskMemo.of(DeskActor.CIO,
                approve ? DeskMemo.Verdict.ADVANCE : DeskMemo.Verdict.REJECT,
                approve ? "승인" : "반려",
                note == null || note.isBlank() ? "(사유 없음)" : note.trim(),
                List.of());

        InvestmentIdea next = idea.withMemo(memo)
                .movedTo(approve ? IdeaStage.CIO_APPROVED : IdeaStage.REJECTED, DeskActor.CIO);
        log.warn("[Desk] ★ CIO 결재: {} → {} ({})", id, next.stage(), approve ? "승인" : "반려");
        return store.save(next);
    }

    // ================================================================ 5. 집행기로

    /**
     * 승인된 아이디어를 집행기로 보낸다 (B1 경로 재사용).
     *
     * <p>주문을 내지 않는다. 프리셋이 만들어지고 자동매매 자격이 생길 뿐이며, 실제로 돌리는 것은
     * 사람이 집행기 화면에서 한다 — 승인 창구가 둘이 되지 않게.
     */
    public InvestmentIdea sendToExecutor(String id) {
        InvestmentIdea idea = store.get(id);
        if (idea.stage() != IdeaStage.CIO_APPROVED) {
            throw new IllegalStateException(
                    "CIO 승인을 받은 아이디어만 집행기로 보낼 수 있다 (현재: " + idea.stage() + ")");
        }
        LocalDate end = LocalDate.now();
        var out = push.push(new ExecutionPushService.PushRequest(
                idea.id(), idea.symbol(), idea.timeframe(),
                end.minusYears(BACKTEST_YEARS).toString(), end.toString(),
                idea.id(), "AI 데스크 결재 완료 (" + idea.title() + ")"));

        InvestmentIdea next = idea.withPreset(out.preset()).movedTo(IdeaStage.LIVE, DeskActor.CIO);
        log.warn("[Desk] 집행기로 보냈다: {} → 프리셋 {}", id, out.preset());
        return store.save(next);
    }

    // ---------------------------------------------------------------- 내부

    /**
     * 판정을 적용한다.
     *
     * <p>{@code HOLD} 는 단계를 옮기지 않는다 — 보류는 진행이 아니다. 메모만 남기므로 사람이
     * 무엇이 부족한지 읽고 자료를 채워 다시 돌릴 수 있다.
     */
    private InvestmentIdea applyVerdict(InvestmentIdea idea, DeskMemo memo,
                                        IdeaStage onAdvance, DeskActor actor) {
        InvestmentIdea withMemo = idea.withMemo(memo);
        InvestmentIdea next = switch (memo.verdict()) {
            case ADVANCE -> withMemo.movedTo(onAdvance, actor);
            case REJECT -> withMemo.movedTo(IdeaStage.REJECTED, actor);
            case HOLD -> withMemo;
        };
        log.info("[Desk] {} 판정: {} → {}", actor, memo.verdict(), next.stage());
        return store.save(next);
    }

    private DeskMemo memoOf(DeskActor actor, JsonNode out) {
        DeskMemo.Verdict verdict;
        try {
            verdict = DeskMemo.Verdict.valueOf(out.path("verdict").asText("HOLD"));
        } catch (IllegalArgumentException e) {
            // 스키마가 enum 을 강제하므로 여기 오면 배선이 어긋난 것이다. 안전한 쪽으로 떨어뜨린다.
            verdict = DeskMemo.Verdict.HOLD;
        }
        return DeskMemo.of(actor, verdict,
                out.path("summary").asText(""), out.path("body").asText(""),
                strings(out.get("concerns")));
    }

    /** 백테스트는 실패할 수 있다(시세 없음 등). 그때는 null 을 주고 리스크가 그 사실을 근거로 쓴다. */
    private BacktestResponseDto tryBacktest(InvestmentIdea idea) {
        LocalDate end = LocalDate.now();
        try {
            return backtests.runSingleMarketBacktest(new SingleMarketBacktestRequestDto(
                    new StrategyParamsDto("BUILDER", Map.of("strategyId", idea.id())),
                    null, idea.symbol(), idea.timeframe(),
                    end.minusYears(BACKTEST_YEARS).toString(), end.toString()));
        } catch (RuntimeException e) {
            log.warn("[Desk] 리스크 검토용 백테스트 실패: {} ({})", idea.id(), e.getMessage());
            return null;
        }
    }

    private String riskContext(InvestmentIdea idea, BacktestResponseDto r) {
        StringBuilder sb = new StringBuilder();
        sb.append("# 검토 대상 아이디어\n\n").append(describe(idea)).append("\n\n# 백테스트 결과\n\n");
        if (r == null) {
            sb.append("**백테스트를 돌리지 못했다** (시세가 없거나 규칙을 해석하지 못했다). ")
                    .append("성적 없이 통과시킬지 판단할 것.\n");
        } else {
            sb.append("- 기간: 최근 ").append(BACKTEST_YEARS).append("년\n")
                    .append("- 총수익률: ").append(fmt(r.totalReturn())).append("%\n")
                    .append("- 최대낙폭: ").append(fmt(r.maxDrawdown())).append("% (양수 크기)\n")
                    .append("- 승률: ").append(fmt(r.winRate())).append("%\n")
                    .append("- 샤프: ").append(fmt(r.sharpeRatio())).append("\n")
                    .append("- 체결 수: ").append(r.tradeCount()).append("\n");
            if (r.marketContext() != null) {
                sb.append("- 읽은 봉 수: ").append(r.marketContext().loadedBarCount()).append("\n");
            }
        }
        return sb.toString();
    }

    private String portfolioContext(InvestmentIdea idea) {
        StringBuilder sb = new StringBuilder();
        sb.append("# 검토 대상 아이디어\n\n").append(describe(idea)).append("\n\n");

        DeskMemo risk = idea.lastMemoBy(DeskActor.RISK);
        if (risk != null) {
            sb.append("# 리스크 팀의 판정\n\n")
                    .append(risk.summary()).append("\n\n").append(risk.body()).append("\n");
            if (!risk.concerns().isEmpty()) {
                sb.append("\n리스크가 밝힌 약점:\n");
                risk.concerns().forEach(c -> sb.append("- ").append(c).append("\n"));
            }
            sb.append("\n");
        }

        sb.append("# 현재 포트폴리오 (집행기)\n\n");
        try {
            // 읽기 전용 조회다. 이 경로로는 주문이 나가지 않는다 (PythonExecutorClient 허용 목록).
            JsonNode portfolio = executor.get("/api/portfolio");
            JsonNode groups = executor.get("/api/groups");
            sb.append("## 보유/포지션\n```json\n").append(pretty(portfolio)).append("\n```\n\n")
                    .append("## 돌고 있는 자동매매 그룹\n```json\n").append(pretty(groups)).append("\n```\n");
        } catch (ExecutorException e) {
            sb.append("**집행기에 닿지 못해 현재 포트폴리오를 모른다** (").append(e.getMessage())
                    .append("). 포트폴리오를 모르는 채로 적합성을 판단할 수 있는지 스스로 판단할 것.\n");
        }
        return sb.toString();
    }

    private String describe(InvestmentIdea idea) {
        StringBuilder sb = new StringBuilder();
        sb.append("- 제목: ").append(idea.title()).append("\n")
                .append("- 종목: ").append(idea.symbol()).append("\n")
                .append("- 주기: ").append(idea.timeframe()).append("\n")
                .append("- 목표 비중: ").append(fmt(idea.targetWeightPct())).append("%\n")
                .append("- 보유 기간: ").append(idea.horizonDays()).append("일\n")
                .append("- 손절: ").append(fmt(idea.stopLossPct())).append("%")
                .append(" / 익절: ").append(fmt(idea.takeProfitPct())).append("%\n\n")
                .append("## 논지\n\n").append(idea.thesis()).append("\n\n")
                .append("## 진입 규칙\n");
        idea.entryRules().forEach(r -> sb.append("- ").append(describeRule(r)).append("\n"));
        sb.append("\n## 청산 규칙\n");
        if (idea.exitRules().isEmpty()) {
            sb.append("- (없음 — 손절·익절만으로 나온다)\n");
        } else {
            idea.exitRules().forEach(r -> sb.append("- ").append(describeRule(r)).append("\n"));
        }
        return sb.toString();
    }

    private String describeRule(RuleDefinition r) {
        StringBuilder sb = new StringBuilder(r.indicator());
        if (!r.params().isEmpty()) {
            sb.append(" ").append(r.params());
        }
        if (r.condition() != null) {
            sb.append(" ").append(r.condition());
        }
        if (r.value() != null) {
            sb.append(" ").append(r.value());
        }
        return sb.toString();
    }

    private void requireStage(InvestmentIdea idea, IdeaStage expected, String what) {
        if (idea.stage() != expected) {
            throw new IllegalStateException(
                    what + "는 " + expected + " 단계에서만 할 수 있다 (현재: " + idea.stage() + ")");
        }
    }

    /** 종목명을 앞에 붙여 목록에서 알아보기 쉽게. 뒤 6자리는 충돌 방지용이다. */
    private String newId(String symbol) {
        String prefix = symbol == null ? "" : symbol.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        if (prefix.isBlank()) {
            prefix = "idea";
        }
        return prefix + "-" + Long.toString(System.currentTimeMillis(), 36);
    }

    private static List<String> strings(JsonNode array) {
        List<String> out = new ArrayList<>();
        if (array != null && array.isArray()) {
            array.forEach(n -> out.add(n.asText()));
        }
        return out;
    }

    private static String fmt(double v) {
        return Double.isFinite(v) ? String.format(Locale.ROOT, "%.2f", v) : "n/a";
    }

    private static String pretty(JsonNode node) {
        try {
            return MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(node);
        } catch (Exception e) {
            return String.valueOf(node);
        }
    }

    /** 화면이 "데스크를 쓸 수 있나"를 묻는 자리. */
    public DeskProperties properties() {
        return props;
    }

    public IdeaStore store() {
        return store;
    }
}
