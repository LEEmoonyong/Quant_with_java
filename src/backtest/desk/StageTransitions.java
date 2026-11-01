package backtest.desk;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * 단계 전이 표 — <b>데스크 전체에서 단계를 바꿀 수 있는 유일한 판정자</b>.
 *
 * <h2>왜 한 곳에 모아 두나</h2>
 *
 * <p>결재선이 코드 여기저기에 흩어지면 "리서치가 좋다고 했으니 바로 돌리자" 같은 지름길이
 * 어느 순간 생긴다. 그 지름길은 리뷰에서도 잘 안 보인다 — 한 줄이기 때문이다. 그래서
 * 전이는 전부 이 표를 거치고, 표에 없으면 예외가 난다.
 *
 * <h2>★ 에이전트는 사람의 결재 단계를 만들 수 없다</h2>
 *
 * <p>{@link IdeaStage#CIO_APPROVED} 로 가는 전이는 {@link DeskActor#CIO} 만 할 수 있고,
 * CIO 는 {@link DeskActor#isAgent()} 가 거짓인 유일한 주체다. 에이전트를 돌리는 코드는
 * 자기 역할({@code RESEARCH}/{@code RISK}/{@code PM})을 넘기므로, 프롬프트가 어떻게
 * 조작되든 이 단계에 닿지 못한다. <b>프롬프트로 뚫을 수 없는 자리에 관문을 두는 것</b>이
 * 요점이다.
 *
 * <h2>기각은 누구나, 되돌리기는 아무도</h2>
 *
 * <p>어느 단계에서든 {@link IdeaStage#REJECTED} 로 갈 수 있다. 반대로 기각된 것을 되살리는
 * 전이는 없다 — 되살리고 싶으면 새 아이디어를 만든다. 기각 이력이 남아 있어야 "왜 이걸
 * 다시 올렸나"를 나중에 물을 수 있다.
 */
public final class StageTransitions {

    /** 각 단계에서 갈 수 있는 다음 단계. 기각은 아래에서 따로 더한다. */
    private static final Map<IdeaStage, Set<IdeaStage>> NEXT = new EnumMap<>(IdeaStage.class);

    /** 그 전이를 할 수 있는 주체. 값이 하나뿐인 것은 결재선이 한 줄이기 때문이다. */
    private static final Map<IdeaStage, DeskActor> MOVER = new EnumMap<>(IdeaStage.class);

    static {
        NEXT.put(IdeaStage.DRAFT, EnumSet.of(IdeaStage.RISK_REVIEWED));
        NEXT.put(IdeaStage.RISK_REVIEWED, EnumSet.of(IdeaStage.PM_APPROVED));
        NEXT.put(IdeaStage.PM_APPROVED, EnumSet.of(IdeaStage.CIO_APPROVED));
        NEXT.put(IdeaStage.CIO_APPROVED, EnumSet.of(IdeaStage.LIVE));
        NEXT.put(IdeaStage.LIVE, EnumSet.noneOf(IdeaStage.class));
        NEXT.put(IdeaStage.REJECTED, EnumSet.noneOf(IdeaStage.class));

        MOVER.put(IdeaStage.RISK_REVIEWED, DeskActor.RISK);
        MOVER.put(IdeaStage.PM_APPROVED, DeskActor.PM);
        // ★ 사람만. 위 docstring 의 "에이전트는 사람의 결재 단계를 만들 수 없다" 가 이 한 줄이다.
        MOVER.put(IdeaStage.CIO_APPROVED, DeskActor.CIO);
        // 집행기로 보내는 것도 사람이 누른다 — 승인과 전송은 다른 행동이다.
        MOVER.put(IdeaStage.LIVE, DeskActor.CIO);
    }

    private StageTransitions() {
    }

    /** 전이가 규칙에 맞지 않을 때. 메시지가 곧 왜 막혔는지의 설명이다. */
    public static class IllegalTransition extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public IllegalTransition(String message) {
            super(message);
        }
    }

    /**
     * {@code from} 에서 {@code to} 로, {@code actor} 가 옮겨도 되는가. 아니면 던진다.
     *
     * @throws IllegalTransition 단계를 건너뛰었거나, 그 주체가 할 수 없는 전이일 때
     */
    public static void check(IdeaStage from, IdeaStage to, DeskActor actor) {
        if (from == null || to == null || actor == null) {
            throw new IllegalTransition("단계와 주체는 전부 필요하다");
        }
        if (from == to) {
            throw new IllegalTransition("같은 단계로는 옮기지 않는다: " + from);
        }
        // 기각은 어느 단계에서든, 누구나 할 수 있다 — 멈추는 쪽은 막지 않는다.
        if (to == IdeaStage.REJECTED) {
            if (from.isTerminal()) {
                throw new IllegalTransition("이미 끝난 아이디어다 (" + from + "). 기각할 것이 없다");
            }
            return;
        }
        if (from.isTerminal()) {
            throw new IllegalTransition("이미 끝난 아이디어다 (" + from + "). 되돌리지 않는다");
        }

        Set<IdeaStage> allowed = NEXT.getOrDefault(from, EnumSet.noneOf(IdeaStage.class));
        if (!allowed.contains(to)) {
            throw new IllegalTransition(
                    "단계를 건너뛸 수 없다: " + from + " → " + to
                            + " (다음은 " + (allowed.isEmpty() ? "없음" : allowed) + " 뿐이다). "
                            + "결재선은 리서치 → 리스크 → PM → CIO 순서다.");
        }

        DeskActor required = MOVER.get(to);
        if (required != actor) {
            throw new IllegalTransition(
                    to + " 단계로는 " + required + " 만 옮길 수 있다 (요청한 주체: " + actor + "). "
                            + (required == DeskActor.CIO
                            ? "최종 투자 결정은 사람이 한다 — 에이전트가 대신 누를 수 없다."
                            : ""));
        }
    }

    /** 던지지 않고 묻고 싶을 때. 화면이 버튼을 비활성화하는 데 쓴다. */
    public static boolean isAllowed(IdeaStage from, IdeaStage to, DeskActor actor) {
        try {
            check(from, to, actor);
            return true;
        } catch (IllegalTransition e) {
            return false;
        }
    }

    /** 이 단계에서 에이전트가 자동으로 진행시킬 수 있는 다음 단계. 없으면 사람 차례다. */
    public static IdeaStage nextAgentStage(IdeaStage from) {
        for (IdeaStage candidate : NEXT.getOrDefault(from, EnumSet.noneOf(IdeaStage.class))) {
            DeskActor mover = MOVER.get(candidate);
            if (mover != null && mover.isAgent()) {
                return candidate;
            }
        }
        return null;
    }
}
