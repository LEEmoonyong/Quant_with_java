package backtest.engine.order;

import backtest.engine.StrategyContext;
import backtest.engine.StrategySignal;

/**
 * 주문 생성기.
 * StrategySignal을 OrderSpec으로 변환한다.
 * 엔진은 OrderSpec을 바탕으로 슬리피지·수수료를 적용해 실제 Order를 생성한다.
 *
 * <p>기본 구현은 StrategySignal을 그대로 OrderSpec으로 변환한다.
 * 커스텀 OrderGenerator는 포지션 스케일링, 브래킷 주문 등 확장 로직을 추가할 수 있다.
 */
@FunctionalInterface
public interface OrderGenerator {

    /**
     * StrategySignal을 실행 가능한 주문 명세로 변환한다.
     *
     * @param signal 전략 신호
     * @param ctx    전략 컨텍스트
     * @return 주문 명세 (엔진이 실제 Order 생성 시 사용)
     */
    OrderSpec toOrderSpec(StrategySignal signal, StrategyContext ctx);

    /**
     * 기본 OrderGenerator: StrategySignal을 그대로 OrderSpec으로 변환.
     */
    static OrderGenerator defaultGenerator() {
        return (signal, ctx) -> OrderSpec.from(signal);
    }
}
