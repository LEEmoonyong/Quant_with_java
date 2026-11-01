package backtest.engine;

import backtest.engine.event.EventBus;
import backtest.engine.event.OnOrderFilledEvent;
import backtest.engine.event.OnOrderRejectedEvent;
import backtest.engine.event.OnOrderSubmittedEvent;
import backtest.engine.event.OnPositionSizeCalculatedEvent;
import backtest.engine.execution.ExecutionConfig;
import backtest.engine.log.OrderRejectionLog;
import backtest.engine.log.PositionSizeCalcLog;

/**
 * 주문 생성 및 체결. 슬리피지·수수료 적용.
 * OnOrderSubmittedEvent, OnOrderFilledEvent, OnPositionSizeCalculatedEvent, OnOrderRejectedEvent 발행.
 */
public class OrderExecutor {

    private final double feeRate;
    private final double slippageRate;
    private final EventBus eventBus;
    private ExecutionConfig executionConfig;
    private int barIndexForLog = -1;

    public OrderExecutor(double feeRate, double slippageRate, EventBus eventBus) {
        this.feeRate = feeRate;
        this.slippageRate = slippageRate;
        this.eventBus = eventBus;
        this.executionConfig = ExecutionConfig.legacy(slippageRate);
    }

    public OrderExecutor(double feeRate, double slippageRate, EventBus eventBus, ExecutionConfig executionConfig) {
        this.feeRate = feeRate;
        this.slippageRate = slippageRate;
        this.eventBus = eventBus;
        this.executionConfig = executionConfig != null ? executionConfig : ExecutionConfig.legacy(slippageRate);
    }

    public void setExecutionConfig(ExecutionConfig config) {
        this.executionConfig = config != null ? config : ExecutionConfig.legacy(slippageRate);
    }

    public void setBarIndexForLog(int index) {
        this.barIndexForLog = index;
    }

    /**
     * 진입 주문 실행. 수량 계산 후 주문 생성 및 이벤트 발행.
     *
     * @return 체결된 Order, 실패 시 null
     */
    public Order executeEntry(StrategySignal signal, Bar bar, double fillPrice,
                              double availableCash, double volumeFillLimitPct) {
        boolean isLong = signal.signal() == Signal.BUY && !signal.isShortSignal();
        double posSizePct = signal.positionSizePct() != null ? signal.positionSizePct() : 0.99;
        double available = availableCash * posSizePct;
        long maxQtyByCash = (long) Math.floor(available / fillPrice);
        double fillable = executionConfig.volumeFillModel().fillableQuantity(bar, maxQtyByCash, volumeFillLimitPct);
        long maxQtyByVolume = (long) fillable;
        long maxQty = Math.min(maxQtyByCash, maxQtyByVolume);

        eventBus.publish(new OnPositionSizeCalculatedEvent(
                PositionSizeCalcLog.of(barIndexForLog, bar.timestamp(), availableCash, volumeFillLimitPct,
                        posSizePct, fillPrice, maxQtyByCash, maxQtyByVolume, maxQty)));

        if (maxQty <= 0) {
            eventBus.publish(new OnOrderRejectedEvent(new OrderRejectionLog(barIndexForLog, bar.timestamp(),
                    OrderRejectionLog.RejectionReason.ZERO_QUANTITY, "maxQty=" + maxQty)));
            return null;
        }

        Order.OrderType type = isLong ? Order.OrderType.BUY : Order.OrderType.SELL;
        double execPrice = executionConfig.slippageModel().apply(bar, isLong, maxQty, fillPrice);
        double fee = maxQty * execPrice * feeRate;
        double cost = isLong ? maxQty * execPrice + fee : 0;
        double proceeds = !isLong ? maxQty * execPrice - fee : 0;
        if (isLong && cost > availableCash) {
            eventBus.publish(new OnOrderRejectedEvent(new OrderRejectionLog(barIndexForLog, bar.timestamp(),
                    OrderRejectionLog.RejectionReason.INSUFFICIENT_CASH, "cost=" + cost + " > cash=" + availableCash)));
            return null;
        }
        if (!isLong && proceeds <= 0) {
            eventBus.publish(new OnOrderRejectedEvent(new OrderRejectionLog(barIndexForLog, bar.timestamp(),
                    OrderRejectionLog.RejectionReason.INVALID_PROCEEDS, "proceeds=" + proceeds)));
            return null;
        }

        Order order = new Order(type, maxQty, fillPrice, execPrice, fee, bar.timestamp(), !isLong);
        eventBus.publish(new OnOrderSubmittedEvent(order, true));
        eventBus.publish(new OnOrderFilledEvent(order, true, signal));
        return order;
    }

    /**
     * 청산 주문 실행.
     */
    public Order executeExit(Position position, double exitPrice, Bar bar) {
        Order.OrderType type = position.isLong() ? Order.OrderType.SELL : Order.OrderType.BUY;
        boolean isBuy = type == Order.OrderType.BUY;
        double execPrice = executionConfig.slippageModel().apply(bar, isBuy, position.getQuantity(), exitPrice);
        double amount = position.getQuantity() * execPrice;
        double fee = amount * feeRate;

        Order order = new Order(type, position.getQuantity(), exitPrice, execPrice, fee,
                bar.timestamp(), position.isShort());
        eventBus.publish(new OnOrderSubmittedEvent(order, false));
        eventBus.publish(new OnOrderFilledEvent(order, false, null));
        return order;
    }
}
