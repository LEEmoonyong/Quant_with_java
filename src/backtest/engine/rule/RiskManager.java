package backtest.engine.rule;

import backtest.engine.Signal;
import backtest.engine.StrategyContext;

/**
 * 리스크 관리.
 * 진입/청산 신호에 손절, 익절, 포지션 크기 파라미터를 부여한다.
 */
public interface RiskManager {

    /**
     * 신호에 적용할 리스크 파라미터를 계산한다.
     *
     * @param ctx    전략 컨텍스트
     * @param signal 진입 신호 (BUY/SHORT) 또는 청산 신호
     * @return 손절/익절/포지션 크기
     */
    RiskParams compute(StrategyContext ctx, Signal signal);
}
