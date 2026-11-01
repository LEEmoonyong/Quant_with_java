package backtest.desk;

/**
 * 투자 아이디어가 지나는 단계.
 *
 * <p>순서가 곧 결재선이다: 리서치가 제안하고, 리스크가 보고, PM 이 포트폴리오에 맞는지 보고,
 * <b>사람(CIO)이 결정</b>하고, 그다음에야 집행기로 간다.
 *
 * <p><b>건너뛸 수 없다.</b> 단계 전이는 {@link StageTransitions} 한 곳에서만 판정하며,
 * 그 표에 없는 이동은 예외다. "리서치가 좋다고 했으니 바로 돌리자"가 코드로 불가능해야 한다.
 */
public enum IdeaStage {

    /** 리서치가 낸 제안. 아직 아무도 검토하지 않았다. */
    DRAFT,

    /** 리스크 팀이 검토했다. 통과했다는 뜻이지 실행해도 된다는 뜻이 아니다. */
    RISK_REVIEWED,

    /** PM 이 현재 포트폴리오에 맞다고 판단했다. 여기까지가 에이전트가 갈 수 있는 끝이다. */
    PM_APPROVED,

    /** ★ 사람(CIO)이 승인했다. <b>에이전트는 이 단계를 만들 수 없다</b> (StageTransitions). */
    CIO_APPROVED,

    /** 집행기로 넘어가 자동매매 자격을 얻었다. */
    LIVE,

    /** 누군가 기각했다. 어느 단계에서든 올 수 있고, 여기서 되돌아가지 않는다. */
    REJECTED;

    /** 사람의 결재가 끝났는가. 집행기로 보낼 수 있는지의 판단 기준이다. */
    public boolean isApprovedByHuman() {
        return this == CIO_APPROVED || this == LIVE;
    }

    public boolean isTerminal() {
        return this == LIVE || this == REJECTED;
    }
}
