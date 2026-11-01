package backtest.desk;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 결재선 검증 — <b>이 파일이 AI 데스크의 안전장치 그 자체다.</b>
 *
 * <p>다른 테스트는 기능이 도는지를 보지만, 이 테스트는 <b>도면 안 되는 것이 안 되는지</b>를 본다.
 * 여기가 깨지면 AI 가 사람의 결재를 대신할 수 있게 됐다는 뜻이고, 그것은 데스크를 만든 이유가
 * 사라졌다는 뜻이다.
 */
class StageTransitionsTest {

    // ================================================================ 핵심

    @Test
    @DisplayName("★ 어떤 에이전트도 CIO 승인 단계를 만들 수 없다")
    void 에이전트는_CIO_승인을_만들_수_없다() {
        for (DeskActor actor : DeskActor.values()) {
            if (!actor.isAgent()) continue;
            for (IdeaStage from : IdeaStage.values()) {
                assertFalse(StageTransitions.isAllowed(from, IdeaStage.CIO_APPROVED, actor),
                        actor + " 가 " + from + " → CIO_APPROVED 를 할 수 있으면 안 된다");
            }
        }
    }

    @Test
    @DisplayName("★ 어떤 에이전트도 LIVE 로 보낼 수 없다 — 집행기 전송도 사람이 누른다")
    void 에이전트는_집행기로_보낼_수_없다() {
        for (DeskActor actor : DeskActor.values()) {
            if (!actor.isAgent()) continue;
            for (IdeaStage from : IdeaStage.values()) {
                assertFalse(StageTransitions.isAllowed(from, IdeaStage.LIVE, actor),
                        actor + " 가 " + from + " → LIVE 를 할 수 있으면 안 된다");
            }
        }
    }

    @Test
    @DisplayName("★ CIO 만 사람의 단계를 만든다")
    void CIO_만_승인한다() {
        StageTransitions.check(IdeaStage.PM_APPROVED, IdeaStage.CIO_APPROVED, DeskActor.CIO);
        StageTransitions.check(IdeaStage.CIO_APPROVED, IdeaStage.LIVE, DeskActor.CIO);
    }

    // ================================================================ 건너뛰기

    @Test
    @DisplayName("단계를 건너뛸 수 없다 — 리서치 직후 승인은 막힌다")
    void 단계를_건너뛸_수_없다() {
        var e = assertThrows(StageTransitions.IllegalTransition.class,
                () -> StageTransitions.check(IdeaStage.DRAFT, IdeaStage.CIO_APPROVED, DeskActor.CIO));
        assertTrue(e.getMessage().contains("건너뛸 수 없다"), e.getMessage());

        assertFalse(StageTransitions.isAllowed(IdeaStage.DRAFT, IdeaStage.PM_APPROVED, DeskActor.PM));
        assertFalse(StageTransitions.isAllowed(IdeaStage.RISK_REVIEWED, IdeaStage.CIO_APPROVED, DeskActor.CIO));
        assertFalse(StageTransitions.isAllowed(IdeaStage.DRAFT, IdeaStage.LIVE, DeskActor.CIO));
    }

    @Test
    @DisplayName("결재선을 순서대로 지나면 통과한다")
    void 순서대로면_통과한다() {
        StageTransitions.check(IdeaStage.DRAFT, IdeaStage.RISK_REVIEWED, DeskActor.RISK);
        StageTransitions.check(IdeaStage.RISK_REVIEWED, IdeaStage.PM_APPROVED, DeskActor.PM);
        StageTransitions.check(IdeaStage.PM_APPROVED, IdeaStage.CIO_APPROVED, DeskActor.CIO);
        StageTransitions.check(IdeaStage.CIO_APPROVED, IdeaStage.LIVE, DeskActor.CIO);
    }

    @Test
    @DisplayName("남의 단계는 옮길 수 없다 — 리스크가 PM 승인을 만들지 못한다")
    void 남의_단계는_못_옮긴다() {
        assertFalse(StageTransitions.isAllowed(IdeaStage.RISK_REVIEWED, IdeaStage.PM_APPROVED, DeskActor.RISK));
        assertFalse(StageTransitions.isAllowed(IdeaStage.DRAFT, IdeaStage.RISK_REVIEWED, DeskActor.PM));
    }

    // ================================================================ 기각

    @Test
    @DisplayName("기각은 어느 단계에서든 누구나 할 수 있다 — 멈추는 쪽은 막지 않는다")
    void 기각은_누구나_한다() {
        for (DeskActor actor : DeskActor.values()) {
            StageTransitions.check(IdeaStage.DRAFT, IdeaStage.REJECTED, actor);
            StageTransitions.check(IdeaStage.RISK_REVIEWED, IdeaStage.REJECTED, actor);
            StageTransitions.check(IdeaStage.PM_APPROVED, IdeaStage.REJECTED, actor);
            StageTransitions.check(IdeaStage.CIO_APPROVED, IdeaStage.REJECTED, actor);
        }
    }

    @Test
    @DisplayName("끝난 아이디어는 되돌리지 않는다")
    void 끝난_것은_되돌리지_않는다() {
        assertThrows(StageTransitions.IllegalTransition.class,
                () -> StageTransitions.check(IdeaStage.REJECTED, IdeaStage.DRAFT, DeskActor.CIO));
        assertThrows(StageTransitions.IllegalTransition.class,
                () -> StageTransitions.check(IdeaStage.REJECTED, IdeaStage.RISK_REVIEWED, DeskActor.RISK));
        assertThrows(StageTransitions.IllegalTransition.class,
                () -> StageTransitions.check(IdeaStage.LIVE, IdeaStage.CIO_APPROVED, DeskActor.CIO));
        assertThrows(StageTransitions.IllegalTransition.class,
                () -> StageTransitions.check(IdeaStage.LIVE, IdeaStage.REJECTED, DeskActor.CIO));
    }

    // ================================================================ 보조

    @Test
    @DisplayName("에이전트가 진행시킬 수 있는 다음 단계는 PM 승인까지다")
    void 에이전트의_끝은_PM_승인이다() {
        assertEquals(IdeaStage.RISK_REVIEWED, StageTransitions.nextAgentStage(IdeaStage.DRAFT));
        assertEquals(IdeaStage.PM_APPROVED, StageTransitions.nextAgentStage(IdeaStage.RISK_REVIEWED));
        // ★ 여기서부터는 사람 차례다.
        assertEquals(null, StageTransitions.nextAgentStage(IdeaStage.PM_APPROVED));
        assertEquals(null, StageTransitions.nextAgentStage(IdeaStage.CIO_APPROVED));
    }

    @Test
    @DisplayName("사람의 결재를 받았는지 한 줄로 답한다")
    void 사람_결재_여부() {
        assertTrue(IdeaStage.CIO_APPROVED.isApprovedByHuman());
        assertTrue(IdeaStage.LIVE.isApprovedByHuman());
        assertFalse(IdeaStage.PM_APPROVED.isApprovedByHuman());
        assertFalse(IdeaStage.RISK_REVIEWED.isApprovedByHuman());
        assertFalse(IdeaStage.DRAFT.isApprovedByHuman());
    }

    @Test
    @DisplayName("CIO 만 사람이다")
    void CIO_만_사람이다() {
        assertFalse(DeskActor.CIO.isAgent());
        assertTrue(DeskActor.RESEARCH.isAgent());
        assertTrue(DeskActor.RISK.isAgent());
        assertTrue(DeskActor.PM.isAgent());
    }
}
