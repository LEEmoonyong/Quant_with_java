package backtest.engine.order;

import backtest.engine.Signal;

/**
 * 주문 명세.
 * Signal 생성과 Order 생성 로직 분리를 위해, SignalGenerator가 만든 StrategySignal을
 * OrderGenerator가 이 스펙으로 변환하고, 엔진은 이 스펙을 바탕으로 실제 Order를 생성한다.
 */
public record OrderSpec(
        Signal signal,
        Double stopLossPct,
        Double takeProfitPct,
        Double positionSizePct,
        boolean isShort
) {
    public static OrderSpec from(backtest.engine.StrategySignal sig) {
        return new OrderSpec(
                sig.signal(),
                sig.stopLossPct(),
                sig.takeProfitPct(),
                sig.positionSizePct() != null ? sig.positionSizePct() : 0.99,
                sig.isShortSignal()
        );
    }
}
