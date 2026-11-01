package backtest.engine;

import backtest.engine.sizing.FixedPercentSizing;
import backtest.engine.sizing.PositionSizingStrategy;

/**
 * 백테스트 엔진에서 사용하는 확장 가능한 전략 인터페이스.
 * StrategyContext를 받아 StrategySignal(매수/매도 + 손절/익절/포지션 비율)을 반환한다.
 */
public interface Strategy {

    /**
     * 현재 시점에서의 매매 신호를 반환한다.
     *
     * @param ctx 전략 컨텍스트 (bars, index, position, cash, equity)
     * @return 매매 신호 (손절/익절/포지션 비율 포함)
     */
    StrategySignal getSignal(StrategyContext ctx);

    /**
     * 포지션 사이징 전략. 전략별로 선택 가능.
     * 기본값: FixedPercentSizing(0.99) - 기존 percent-of-equity 방식.
     */
    default PositionSizingStrategy positionSizingStrategy() {
        return FixedPercentSizing.defaultSizing();
    }

    /**
     * 전략 식별자. 로깅·비교용.
     */
    default String name() {
        return this.getClass().getSimpleName();
    }
}
