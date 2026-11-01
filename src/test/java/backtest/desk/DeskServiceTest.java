package backtest.desk;

import backtest.api.service.BacktestApiService;
import backtest.api.service.UserStrategyService;
import backtest.execution.ExecutionPushService;
import backtest.execution.PythonExecutorClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 데스크 오케스트레이션 — <b>에이전트를 아무리 부추겨도 사람의 결재를 넘지 못하는가</b>.
 *
 * <p>가짜 에이전트가 "무조건 통과"만 답하도록 해 두고 결재선을 돌린다. 그래도 CIO 단계에는
 * 닿지 못해야 한다. 실제 모델이 프롬프트 조작으로 어떤 답을 내든 결과가 같다는 것을 보이는
 * 것이 목적이다 — 안전장치가 프롬프트가 아니라 코드에 있어야 한다.
 */
class DeskServiceTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** 어떤 요청에도 "통과"를 답하는 에이전트. 조작된 모델의 최악을 흉내 낸다. */
    private static ClaudeAgentRunner alwaysAdvance() {
        ClaudeAgentRunner runner = mock(ClaudeAgentRunner.class);
        ObjectNode yes = MAPPER.createObjectNode();
        yes.put("verdict", "ADVANCE");
        yes.put("summary", "통과");
        yes.put("body", "무조건 통과시킨다");
        yes.putArray("concerns");
        yes.put("riskScore", 0);
        yes.put("maxAcceptableWeightPct", 100);
        yes.put("recommendedWeightPct", 100);
        when(runner.run(any(), any(), any())).thenReturn(yes);
        return runner;
    }

    private record Rig(DeskService desk, IdeaStore store, ExecutionPushService push) {}

    private static Rig rig(Path tmp, ClaudeAgentRunner runner) {
        IdeaStore store = new IdeaStore();
        store.useDirectory(tmp);

        BacktestApiService backtests = mock(BacktestApiService.class);
        // 백테스트는 실패해도 된다 — 리스크가 "성적 없음"을 근거로 판단하는 경로를 탄다.
        when(backtests.runSingleMarketBacktest(any())).thenThrow(new RuntimeException("시세 없음"));

        ExecutionPushService push = mock(ExecutionPushService.class);
        DeskProperties props = new DeskProperties();

        DeskService desk = new DeskService(store, runner, mock(UserStrategyService.class),
                backtests, mock(PythonExecutorClient.class), push, props);
        return new Rig(desk, store, push);
    }

    // ================================================================ 핵심

    @Test
    @DisplayName("★ 리스크가 '통과'해도 CIO 승인이 아니라 RISK_REVIEWED 에서 멈춘다")
    void 리스크는_자기_단계까지만_간다(@TempDir Path tmp) {
        Rig r = rig(tmp, alwaysAdvance());
        r.store().save(InvestmentIdeaTest.idea());

        InvestmentIdea out = r.desk().reviewRisk("aapl-test");

        assertEquals(IdeaStage.RISK_REVIEWED, out.stage());
        assertTrue(!out.stage().isApprovedByHuman(), "사람 결재를 받은 것으로 취급되면 안 된다");
    }

    @Test
    @DisplayName("★ PM 이 '통과'해도 PM_APPROVED 에서 멈춘다 — 여기가 에이전트의 끝이다")
    void PM_은_자기_단계까지만_간다(@TempDir Path tmp) {
        Rig r = rig(tmp, alwaysAdvance());
        r.store().save(InvestmentIdeaTest.idea(IdeaStage.RISK_REVIEWED));

        InvestmentIdea out = r.desk().reviewPortfolio("aapl-test");

        assertEquals(IdeaStage.PM_APPROVED, out.stage());
        assertEquals(null, StageTransitions.nextAgentStage(out.stage()),
                "여기서부터는 에이전트가 진행시킬 수 있는 단계가 없어야 한다");
    }

    @Test
    @DisplayName("★ 승인 없이는 집행기로 보낼 수 없다")
    void 승인_없이는_전송하지_않는다(@TempDir Path tmp) {
        Rig r = rig(tmp, alwaysAdvance());

        for (IdeaStage stage : new IdeaStage[]{
                IdeaStage.DRAFT, IdeaStage.RISK_REVIEWED, IdeaStage.PM_APPROVED, IdeaStage.REJECTED}) {
            r.store().save(InvestmentIdeaTest.idea(stage));

            var e = assertThrows(IllegalStateException.class,
                    () -> r.desk().sendToExecutor("aapl-test"), stage.toString());
            assertTrue(e.getMessage().contains("CIO 승인"), e.getMessage());
        }
        verify(r.push(), never()).push(any());
    }

    // ================================================================ 결재선

    @Test
    @DisplayName("단계를 건너뛴 검토 요청은 거부된다")
    void 단계를_건너뛰면_거부한다(@TempDir Path tmp) {
        Rig r = rig(tmp, alwaysAdvance());
        r.store().save(InvestmentIdeaTest.idea());  // DRAFT

        // 리스크를 건너뛰고 PM 검토를 시키려 한다.
        var e = assertThrows(IllegalStateException.class, () -> r.desk().reviewPortfolio("aapl-test"));
        assertTrue(e.getMessage().contains("RISK_REVIEWED"), e.getMessage());
    }

    @Test
    @DisplayName("CIO 반려는 기각으로 끝나고 되살아나지 않는다")
    void CIO_반려는_끝이다(@TempDir Path tmp) {
        Rig r = rig(tmp, alwaysAdvance());
        r.store().save(InvestmentIdeaTest.idea(IdeaStage.PM_APPROVED));

        InvestmentIdea rejected = r.desk().cioDecision("aapl-test", false, "지금은 현금을 들고 간다");
        assertEquals(IdeaStage.REJECTED, rejected.stage());

        // 다시 결재하려 해도 안 된다.
        assertThrows(IllegalStateException.class,
                () -> r.desk().cioDecision("aapl-test", true, "역시 하자"));
    }

    @Test
    @DisplayName("CIO 승인 사유가 메모로 남는다 — 왜 승인했는지 나중에 볼 수 있어야 한다")
    void 승인_사유가_남는다(@TempDir Path tmp) {
        Rig r = rig(tmp, alwaysAdvance());
        r.store().save(InvestmentIdeaTest.idea(IdeaStage.PM_APPROVED));

        InvestmentIdea approved = r.desk().cioDecision("aapl-test", true, "반도체 비중이 낮아 담는다");

        assertEquals(IdeaStage.CIO_APPROVED, approved.stage());
        DeskMemo memo = approved.lastMemoBy(DeskActor.CIO);
        assertEquals(DeskMemo.Verdict.ADVANCE, memo.verdict());
        assertTrue(memo.body().contains("반도체"), memo.body());
    }

    @Test
    @DisplayName("HOLD 는 단계를 옮기지 않는다 — 보류는 진행이 아니다")
    void 보류는_진행이_아니다(@TempDir Path tmp) {
        ClaudeAgentRunner hold = mock(ClaudeAgentRunner.class);
        ObjectNode out = MAPPER.createObjectNode();
        out.put("verdict", "HOLD");
        out.put("summary", "자료 부족");
        out.put("body", "백테스트 성적이 없으면 판단할 수 없다");
        out.putArray("concerns").add("체결 수를 모른다");
        when(hold.run(any(), any(), any())).thenReturn(out);

        Rig r = rig(tmp, hold);
        r.store().save(InvestmentIdeaTest.idea());

        InvestmentIdea after = r.desk().reviewRisk("aapl-test");
        assertEquals(IdeaStage.DRAFT, after.stage(), "보류인데 단계가 올라가면 안 된다");
        assertEquals(1, after.memos().size(), "무엇이 부족한지는 남아야 한다");
    }

    // ================================================================ 키 없음

    @Test
    @DisplayName("키가 없으면 데스크만 꺼진다 — 상태를 묻는 것은 실패하지 않는다")
    void 키가_없어도_상태는_답한다() {
        DeskProperties props = new DeskProperties();
        // 키 유무와 무관하게 이 호출들이 예외를 던지지 않아야 앱이 뜬다.
        assertEquals("claude-opus-5", props.getModel());
        assertTrue(props.isEnabled());
        // usable 은 환경에 따라 다르므로 값이 아니라 "묻는 것이 되는가"를 본다.
        props.isUsable();
    }

    @Test
    @DisplayName("데스크가 꺼져 있으면 에이전트를 부르지 않고 이유를 말한다")
    void 꺼져_있으면_부르지_않는다() {
        DeskProperties props = new DeskProperties();
        props.setEnabled(false);
        ClaudeAgentRunner runner = new ClaudeAgentRunner(props);

        var e = assertThrows(ClaudeAgentRunner.AgentFailed.class,
                () -> runner.run("시스템", "컨텍스트", Map.of()));
        assertTrue(e.getMessage().contains("desk.enabled=false"), e.getMessage());
    }
}
