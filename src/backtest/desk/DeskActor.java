package backtest.desk;

/**
 * 데스크에서 무언가를 한 주체.
 *
 * <p><b>이 열거형이 안전장치의 핵심이다.</b> 단계 전이를 판정할 때 "누가 했나"를 함께 보므로,
 * 에이전트가 사람의 결재 단계를 만들어 내는 것이 타입 수준에서 불가능해진다
 * ({@link StageTransitions}).
 */
public enum DeskActor {

    /** 리서치/애널리스트 AI. 아이디어를 만든다. */
    RESEARCH(true),

    /** 리스크 관리 AI. 리스크 대비 수익률과 기각 사유를 본다. */
    RISK(true),

    /** 포트폴리오 매니저 AI. 현재 포트폴리오와의 적합성을 본다. */
    PM(true),

    /** ★ 사람. 최종 투자 결정을 한다. <b>AI 가 아니다.</b> */
    CIO(false);

    private final boolean agent;

    DeskActor(boolean agent) {
        this.agent = agent;
    }

    /** AI 인가. 참이면 사람의 결재 단계로 가는 전이를 할 수 없다. */
    public boolean isAgent() {
        return agent;
    }
}
