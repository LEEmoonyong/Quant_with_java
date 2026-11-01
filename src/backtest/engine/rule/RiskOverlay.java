package backtest.engine.rule;

import backtest.engine.StrategyContext;
import backtest.engine.StrategySignal;

/**
 * 리스크 오버레이.
 * 진입/청산 신호에 대해 추가 검증 또는 수정(포지션 축소 등)을 수행한다.
 * 전략 조립 시 선택적으로 붙일 수 있는 확장 포인트.
 */
@FunctionalInterface
public interface RiskOverlay {

    /**
     * 원본 신호에 리스크 검증/수정을 적용한다.
     *
     * @param ctx        전략 컨텍스트
     * @param rawSignal  원본 신호
     * @return 수정된 신호. 차단 시 HOLD 반환.
     */
    StrategySignal apply(StrategyContext ctx, StrategySignal rawSignal);

    /**
     * 패스스루 (변경 없이 그대로 통과).
     */
    static RiskOverlay passThrough() {
        return (ctx, sig) -> sig;
    }
}
