package backtest.desk;

import backtest.builder.RuleDefinition;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * 투자 아이디어 — 데스크가 주고받는 <b>한 덩어리</b>.
 *
 * <h2>왜 논지와 규칙을 한 객체에 두나</h2>
 *
 * <p>"모멘텀이 좋아 보인다"는 실행할 수 없고, 진입 규칙만 있는 것은 왜 사는지 알 수 없다.
 * 아이디어는 <b>둘 다 있어야</b> 결재선을 지날 수 있다 — 리스크 팀은 규칙을 백테스트해야
 * 판정할 수 있고, CIO 는 논지를 읽어야 결정할 수 있다.
 *
 * <h2>트레이딩은 따르기만 하면 된다</h2>
 *
 * <p>어떻게 사고({@code entryRules}) 어떻게 팔고({@code exitRules}, {@code stopLossPct},
 * {@code takeProfitPct}) 얼마나 담고({@code targetWeightPct}) 얼마나 들고 있을지
 * ({@code horizonDays})가 전부 여기 있다. 집행 쪽이 판단할 것을 남겨 두지 않는 것이 목적이다 —
 * 판단이 두 군데서 일어나면 왜 그렇게 매매됐는지 아무도 설명할 수 없다.
 *
 * <h2>불변이다</h2>
 *
 * <p>단계를 옮기거나 메모를 붙이면 <b>새 객체</b>가 나온다. 이력이 덮어써지지 않아야
 * "리스크가 뭐라고 했는데 PM 이 뒤집었나"를 나중에 볼 수 있다.
 */
public record InvestmentIdea(
        String id,
        String title,
        String symbol,
        /** 왜 이 종목을 사는가. 사람이 읽는 글이다. */
        String thesis,
        /** 자바 타임프레임 (D1 등). 집행기로 보낼 때 변환된다 (TimeframeBridge). */
        String timeframe,
        List<RuleDefinition> entryRules,
        List<RuleDefinition> exitRules,
        /** 포트폴리오에서 차지할 목표 비중(%). */
        double targetWeightPct,
        /** 예상 보유 기간(일). 0 이면 정하지 않았다는 뜻이다. */
        int horizonDays,
        double stopLossPct,
        double takeProfitPct,
        IdeaStage stage,
        List<DeskMemo> memos,
        /** 집행기에 만들어진 프리셋 이름. LIVE 가 되기 전에는 null. */
        String presetName,
        Instant createdAt,
        Instant updatedAt
) {

    public InvestmentIdea {
        entryRules = entryRules != null ? List.copyOf(entryRules) : List.of();
        exitRules = exitRules != null ? List.copyOf(exitRules) : List.of();
        memos = memos != null ? List.copyOf(memos) : List.of();
        stage = stage != null ? stage : IdeaStage.DRAFT;
        createdAt = createdAt != null ? createdAt : Instant.now();
        updatedAt = updatedAt != null ? updatedAt : createdAt;
    }

    /**
     * 결재선을 지날 수 있는 상태인가.
     *
     * <p>비어 있는 규칙으로 만들어진 아이디어가 리스크 검토까지 올라가면, 리스크 팀은
     * 백테스트할 것이 없어 "판정 불가"를 내고 결재선이 헛돈다. 만들 때 한 번 막는다.
     */
    public void validate() {
        require(id, "id");
        require(title, "title");
        require(symbol, "symbol");
        require(thesis, "thesis");
        require(timeframe, "timeframe");
        if (entryRules.isEmpty()) {
            throw new IllegalArgumentException(
                    "진입 규칙이 없는 아이디어는 검토할 수 없다 — 리스크 팀이 백테스트할 것이 없다");
        }
        if (targetWeightPct <= 0 || targetWeightPct > 100) {
            throw new IllegalArgumentException("목표 비중은 0 초과 100 이하여야 한다: " + targetWeightPct);
        }
        if (stopLossPct <= 0) {
            // 손절 없는 아이디어를 결재선에 올리지 않는다. 집행기 리스크 규칙도 같은 것을 본다.
            throw new IllegalArgumentException(
                    "손절이 없는 아이디어는 받지 않는다 — 최대 손실을 모르는 계획은 계획이 아니다");
        }
    }

    /** 메모를 붙인다. 단계는 그대로 — 단계는 {@link #movedTo} 로만 바뀐다. */
    public InvestmentIdea withMemo(DeskMemo memo) {
        List<DeskMemo> next = new ArrayList<>(memos);
        next.add(memo);
        return new InvestmentIdea(id, title, symbol, thesis, timeframe, entryRules, exitRules,
                targetWeightPct, horizonDays, stopLossPct, takeProfitPct, stage, next,
                presetName, createdAt, Instant.now());
    }

    /**
     * 단계를 옮긴다. <b>{@link StageTransitions} 를 반드시 거친다.</b>
     *
     * @throws StageTransitions.IllegalTransition 건너뛰었거나 그 주체가 할 수 없는 전이일 때
     */
    public InvestmentIdea movedTo(IdeaStage next, DeskActor actor) {
        StageTransitions.check(stage, next, actor);
        return new InvestmentIdea(id, title, symbol, thesis, timeframe, entryRules, exitRules,
                targetWeightPct, horizonDays, stopLossPct, takeProfitPct, next, memos,
                presetName, createdAt, Instant.now());
    }

    /** 집행기 프리셋 이름을 기록한다. 전송이 끝난 뒤에만 부른다. */
    public InvestmentIdea withPreset(String preset) {
        return new InvestmentIdea(id, title, symbol, thesis, timeframe, entryRules, exitRules,
                targetWeightPct, horizonDays, stopLossPct, takeProfitPct, stage, memos,
                preset, createdAt, Instant.now());
    }

    /** 마지막으로 이 주체가 남긴 메모. 화면이 "리스크가 뭐라고 했나"를 뽑을 때 쓴다. */
    public DeskMemo lastMemoBy(DeskActor actor) {
        DeskMemo found = null;
        for (DeskMemo memo : memos) {
            if (memo.actor() == actor) {
                found = memo;
            }
        }
        return found;
    }

    private static void require(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " 는 필수다");
        }
    }
}
