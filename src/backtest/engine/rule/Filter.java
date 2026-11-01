package backtest.engine.rule;

import backtest.engine.StrategyContext;

/**
 * 신호 필터.
 * 진입 전 시장 조건을 검사한다. allow()가 false이면 진입 신호가 무시된다.
 * 예: 추세 필터(상승 추세에서만 롱), 변동성 필터, 시간대 필터 등
 */
@FunctionalInterface
public interface Filter {

    /**
     * 현재 조건에서 거래를 허용할지 여부.
     *
     * @param ctx 전략 컨텍스트
     * @return true = 진입 가능, false = 진입 차단
     */
    boolean allow(StrategyContext ctx);
}
