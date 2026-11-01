package backtest.engine.sizing;

/**
 * 포지션 사이징 전략.
 * 진입 시 체결 수량(quantity)을 계산한다.
 */
@FunctionalInterface
public interface PositionSizingStrategy {

    /**
     * 진입 체결 수량 계산.
     *
     * @param ctx 사이징 컨텍스트 (bars, fillPrice, cash, equity, stopLoss 등)
     * @return 주문 수량 (0 이하면 진입 불가)
     */
    double calculateQuantity(PositionSizingContext ctx);
}
