package backtest.engine;

import java.time.LocalDateTime;

/**
 * 실행된 주문.
 * 수수료와 슬리피지가 반영된 실제 체결 가격과 금액을 포함한다.
 * isShort: true = 숏 진입(SELL) 또는 숏 청산(BUY)
 */
public record Order(
        OrderType type,
        double quantity,
        double price,
        double executedPrice,
        double fee,
        LocalDateTime timestamp,
        boolean isShort
) {
    public Order(OrderType type, double quantity, double price, double executedPrice,
                 double fee, LocalDateTime timestamp) {
        this(type, quantity, price, executedPrice, fee, timestamp, false);
    }

    public Order {
        if (quantity <= 0 || price <= 0 || executedPrice <= 0 || fee < 0) {
            throw new IllegalArgumentException("잘못된 주문 파라미터입니다.");
        }
    }

    public double getAmount() {
        return quantity * executedPrice;
    }

    public enum OrderType {
        BUY,
        SELL
    }
}
