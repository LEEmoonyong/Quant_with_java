package backtest.desk;

import backtest.builder.RuleCombineMode;
import backtest.builder.RuleDefinition;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 아이디어 객체와 저장소.
 *
 * <p>검증의 무게는 <b>불완전한 아이디어가 결재선에 오르지 못하는가</b>에 있다. 손절 없는
 * 아이디어나 규칙 없는 아이디어가 리스크 검토까지 올라가면 결재선이 헛돈다.
 */
class InvestmentIdeaTest {

    static InvestmentIdea idea() {
        return idea(IdeaStage.DRAFT);
    }

    static InvestmentIdea idea(IdeaStage stage) {
        return new InvestmentIdea(
                "aapl-test", "AAPL 되돌림 매수", "AAPL",
                "과매도 구간에서 되돌림을 노린다.", "D1",
                List.of(new RuleDefinition("RSI", Map.of("period", 14, "oversold", 30),
                        null, null, RuleCombineMode.AND)),
                List.of(new RuleDefinition("RSI_OVERBOUGHT_EXIT", Map.of(),
                        null, null, RuleCombineMode.AND)),
                10.0, 30, 5.0, 15.0,
                stage, List.of(), null, null, null);
    }

    // ================================================================ 검증

    @Test
    @DisplayName("★ 손절이 없는 아이디어는 받지 않는다")
    void 손절이_없으면_거부한다() {
        InvestmentIdea bad = new InvestmentIdea(
                "x", "t", "AAPL", "논지", "D1",
                idea().entryRules(), List.of(), 10.0, 30, /* stopLoss */ 0.0, 15.0,
                IdeaStage.DRAFT, List.of(), null, null, null);

        var e = assertThrows(IllegalArgumentException.class, bad::validate);
        assertTrue(e.getMessage().contains("손절"), e.getMessage());
    }

    @Test
    @DisplayName("★ 진입 규칙이 없으면 받지 않는다 — 리스크가 백테스트할 것이 없다")
    void 진입_규칙이_없으면_거부한다() {
        InvestmentIdea bad = new InvestmentIdea(
                "x", "t", "AAPL", "논지", "D1",
                List.of(), List.of(), 10.0, 30, 5.0, 15.0,
                IdeaStage.DRAFT, List.of(), null, null, null);

        var e = assertThrows(IllegalArgumentException.class, bad::validate);
        assertTrue(e.getMessage().contains("진입 규칙"), e.getMessage());
    }

    @Test
    @DisplayName("비중이 0 이하거나 100 초과면 받지 않는다")
    void 비중_범위를_본다() {
        for (double weight : new double[]{0.0, -5.0, 101.0}) {
            InvestmentIdea bad = new InvestmentIdea(
                    "x", "t", "AAPL", "논지", "D1",
                    idea().entryRules(), List.of(), weight, 30, 5.0, 15.0,
                    IdeaStage.DRAFT, List.of(), null, null, null);
            assertThrows(IllegalArgumentException.class, bad::validate, "weight=" + weight);
        }
    }

    // ================================================================ 불변성

    @Test
    @DisplayName("메모를 붙여도 원본은 그대로다 — 이력이 덮어써지지 않아야 한다")
    void 불변이다() {
        InvestmentIdea first = idea();
        InvestmentIdea second = first.withMemo(
                DeskMemo.of(DeskActor.RISK, DeskMemo.Verdict.ADVANCE, "요약", "본문", List.of("약점")));

        assertEquals(0, first.memos().size(), "원본이 바뀌면 안 된다");
        assertEquals(1, second.memos().size());
        assertEquals(IdeaStage.DRAFT, second.stage(), "메모는 단계를 바꾸지 않는다");
    }

    @Test
    @DisplayName("★ 단계 이동은 결재선 판정을 거친다")
    void 단계_이동은_판정을_거친다() {
        InvestmentIdea draft = idea();

        // 리서치 직후 CIO 승인 — 건너뛰기라 막힌다.
        assertThrows(StageTransitions.IllegalTransition.class,
                () -> draft.movedTo(IdeaStage.CIO_APPROVED, DeskActor.CIO));

        // PM 이 승인 단계를 만들려 해도 막힌다.
        InvestmentIdea reviewed = idea(IdeaStage.PM_APPROVED);
        assertThrows(StageTransitions.IllegalTransition.class,
                () -> reviewed.movedTo(IdeaStage.CIO_APPROVED, DeskActor.PM));

        // 사람은 된다.
        assertEquals(IdeaStage.CIO_APPROVED,
                reviewed.movedTo(IdeaStage.CIO_APPROVED, DeskActor.CIO).stage());
    }

    @Test
    @DisplayName("마지막 메모를 주체별로 뽑는다")
    void 주체별_마지막_메모() {
        InvestmentIdea withMemos = idea()
                .withMemo(DeskMemo.of(DeskActor.RISK, DeskMemo.Verdict.HOLD, "첫 판정", "본문1", List.of()))
                .withMemo(DeskMemo.of(DeskActor.RISK, DeskMemo.Verdict.ADVANCE, "두번째", "본문2", List.of()));

        assertEquals("두번째", withMemos.lastMemoBy(DeskActor.RISK).summary());
        assertEquals(null, withMemos.lastMemoBy(DeskActor.PM));
    }

    // ================================================================ 저장소

    @Test
    @DisplayName("저장하고 읽으면 메모와 단계가 살아 있다")
    void 저장소_왕복(@org.junit.jupiter.api.io.TempDir Path tmp) {
        IdeaStore store = new IdeaStore();
        store.useDirectory(tmp);

        InvestmentIdea saved = store.save(idea()
                .withMemo(DeskMemo.of(DeskActor.RISK, DeskMemo.Verdict.ADVANCE, "통과", "본문",
                        List.of("체결이 적다"))));

        InvestmentIdea read = store.get(saved.id());
        assertEquals("AAPL", read.symbol());
        assertEquals(1, read.memos().size());
        assertEquals(DeskActor.RISK, read.memos().get(0).actor());
        assertEquals("체결이 적다", read.memos().get(0).concerns().get(0));
        assertNotNull(read.createdAt(), "Instant 직렬화가 돌아야 한다");
        assertEquals(1, store.list().size());
    }

    @Test
    @DisplayName("id 가 파일명으로 위험하면 저장하지 않는다")
    void 위험한_id_는_거부한다(@org.junit.jupiter.api.io.TempDir Path tmp) {
        IdeaStore store = new IdeaStore();
        store.useDirectory(tmp);

        for (String bad : new String[]{"../escape", "a/b", "UPPER", ""}) {
            InvestmentIdea idea = new InvestmentIdea(
                    bad, "t", "AAPL", "논지", "D1", idea().entryRules(), List.of(),
                    10.0, 30, 5.0, 15.0, IdeaStage.DRAFT, List.of(), null, null, null);
            assertThrows(IllegalArgumentException.class, () -> store.save(idea), bad);
        }
    }
}
