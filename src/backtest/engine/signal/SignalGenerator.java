package backtest.engine.signal;

import backtest.engine.StrategyContext;
import backtest.engine.StrategySignal;

/**
 * 신호 생성기.
 * EntryRule, ExitRule, Filter 등을 조합해 StrategySignal을 생성한다.
 * Signal 생성과 Order 생성 로직이 분리되며, 이 인터페이스는 신호 생성만 담당한다.
 */
public interface SignalGenerator {

    /**
     * 현재 시점에서의 매매 신호를 반환한다.
     *
     * @param ctx 전략 컨텍스트
     * @return 매매 신호 (손절/익절/포지션 비율 포함)
     */
    StrategySignal getSignal(StrategyContext ctx);

    /**
     * 전략 식별자. 로깅·비교용.
     */
    default String name() {
        return this.getClass().getSimpleName();
    }
}
