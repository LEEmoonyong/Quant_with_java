package backtest.engine;

import backtest.engine.event.EventBus;
import backtest.engine.event.OnAssetChangeEvent;
import backtest.engine.event.OnOrderFilledEvent;
import backtest.engine.event.OnPortfolioUpdatedEvent;
import backtest.engine.event.OnPositionClosedEvent;
import backtest.engine.event.OnPositionOpenedEvent;
import backtest.engine.log.AssetChangeLog;
import backtest.engine.log.AssetChangeLog.AssetChangeReason;
import backtest.engine.margin.MarginAccount;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 백테스트 포트폴리오. 현금·포지션·거래 관리.
 * OnOrderFilledEvent 수신 시 상태 갱신, OnPositionOpened/Closed/PortfolioUpdated 발행.
 */
public class BacktestPortfolio {

    private final MarginAccount margin;
    private final EventBus eventBus;
    private final List<Trade> trades = new ArrayList<>();
    private final List<Order> orders = new ArrayList<>();
    private final List<Double> equityCurve = new ArrayList<>();

    private Position currentPosition;
    private int barIndexForLog = -1;
    private double lastEquity;

    public BacktestPortfolio(MarginAccount margin, EventBus eventBus) {
        this.margin = margin;
        this.eventBus = eventBus;
        this.lastEquity = margin.getCash();
        equityCurve.add(margin.getCash());

        eventBus.subscribe(OnOrderFilledEvent.class, this::onOrderFilled);
    }

    private void onOrderFilled(OnOrderFilledEvent e) {
        Order order = e.order();
        boolean isEntry = e.isEntry();
        orders.add(order);

        double cashBefore = margin.getCash();
        double equityBefore = getEquity();

        if (isEntry) {
            boolean isLong = order.type() == Order.OrderType.BUY && !order.isShort();
            double execPrice = order.executedPrice();
            Double sl = null, tp = null;
            if (e.signal() != null && e.signal().hasStopLoss()) {
                sl = isLong ? execPrice * (1 - e.signal().stopLossPct()) : execPrice * (1 + e.signal().stopLossPct());
            }
            if (e.signal() != null && e.signal().hasTakeProfit()) {
                tp = isLong ? execPrice * (1 + e.signal().takeProfitPct()) : execPrice * (1 - e.signal().takeProfitPct());
            }
            currentPosition = new Position(
                    order.isShort() ? PositionSide.SHORT : PositionSide.LONG,
                    order.quantity(), execPrice, order.timestamp(), order, sl, tp);
            if (isLong) {
                double cost = order.quantity() * execPrice + order.fee();
                margin.deductCash(cost);
                eventBus.publish(new OnAssetChangeEvent(new AssetChangeLog(barIndexForLog, order.timestamp(),
                        AssetChangeReason.ENTRY_COST, cashBefore, margin.getCash(), equityBefore, getEquity(), -cost, "LONG entry")));
            } else {
                double proceeds = order.quantity() * execPrice - order.fee();
                margin.addCash(proceeds);
                eventBus.publish(new OnAssetChangeEvent(new AssetChangeLog(barIndexForLog, order.timestamp(),
                        AssetChangeReason.ENTRY_COST, cashBefore, margin.getCash(), equityBefore, getEquity(), proceeds, "SHORT entry")));
            }
            eventBus.publish(new OnPositionOpenedEvent(currentPosition));
        } else {
            Trade trade = createTrade(currentPosition, order);
            trades.add(trade);
            if (currentPosition.isLong()) {
                double proceeds = order.quantity() * order.executedPrice() - order.fee();
                margin.addCash(proceeds);
                eventBus.publish(new OnAssetChangeEvent(new AssetChangeLog(barIndexForLog, order.timestamp(),
                        AssetChangeReason.EXIT_PROCEEDS, cashBefore, margin.getCash(), equityBefore, getEquity(), proceeds, "LONG exit")));
            } else {
                double cost = order.quantity() * order.executedPrice() + order.fee();
                margin.deductCash(cost);
                eventBus.publish(new OnAssetChangeEvent(new AssetChangeLog(barIndexForLog, order.timestamp(),
                        AssetChangeReason.EXIT_PROCEEDS, cashBefore, margin.getCash(), equityBefore, getEquity(), -cost, "SHORT exit")));
            }
            currentPosition = null;
            eventBus.publish(new OnPositionClosedEvent(trade));
        }

        double equity = getEquity();
        eventBus.publish(new OnPortfolioUpdatedEvent(margin.getCash(), equity,
                currentPosition != null ? 1 : 0));
        lastEquity = equity;
    }

    private Trade createTrade(Position pos, Order exitOrder) {
        double pnl;
        if (pos.isLong()) {
            double netProceeds = exitOrder.quantity() * exitOrder.executedPrice() - exitOrder.fee();
            pnl = netProceeds - (pos.getQuantity() * pos.getEntryPrice()) - pos.getEntryOrder().fee();
        } else {
            double coverCost = exitOrder.quantity() * exitOrder.executedPrice() + exitOrder.fee();
            pnl = (pos.getQuantity() * pos.getEntryPrice()) - coverCost - pos.getEntryOrder().fee()
                    - exitOrder.fee() - pos.getBorrowFeeAccrued();
        }
        double returnPct = (pnl / (pos.getQuantity() * pos.getEntryPrice())) * 100.0;
        return new Trade(pos.getEntryOrder(), exitOrder, pos.getSide(), pos.getQuantity(),
                pnl, returnPct, pos.getBorrowFeeAccrued(), pos.getEntryTime(), exitOrder.timestamp(), false);
    }

    public double getEquity() {
        return getEquity(null);
    }

    public double getEquity(Double currentPrice) {
        if (currentPosition != null && currentPrice != null) {
            return margin.getEquity(List.of(currentPosition), currentPrice);
        }
        return margin.getCash();
    }

    public void recordEquity(double equity) {
        equityCurve.add(equity);
    }

    public void addBorrowFeeToPosition(double fee) {
        if (currentPosition != null) {
            currentPosition.addBorrowFee(fee);
        }
    }

    public void updatePeakEquity(double equity) {
        margin.updatePeakEquity(equity);
    }

    public void setBarIndexForLog(int index) {
        this.barIndexForLog = index;
    }

    public Position getCurrentPosition() {
        return currentPosition;
    }

    public MarginAccount getMargin() {
        return margin;
    }

    public List<Trade> getTrades() {
        return Collections.unmodifiableList(trades);
    }

    public List<Order> getOrders() {
        return Collections.unmodifiableList(orders);
    }

    public List<Double> getEquityCurve() {
        return Collections.unmodifiableList(equityCurve);
    }
}
