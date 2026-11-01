package backtest.portfolio;

import backtest.engine.Bar;
import backtest.portfolio.guard.DrawdownGuard;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * 멀티 종목 포트폴리오 백테스트 엔진.
 */
public class PortfolioEngine {

    private final PortfolioConfig config;
    private final MultiAssetTimeSeries data;

    public PortfolioEngine(PortfolioConfig config, MultiAssetTimeSeries data) {
        this.config = config;
        this.data = data;
    }

    public PortfolioResult run(PortfolioStrategy strategy) {
        Portfolio portfolio = new Portfolio(config.initialCapital());
        DrawdownGuard guard = config.maxPortfolioDrawdownPct() != null
                ? new DrawdownGuard(config.maxPortfolioDrawdownPct()) : null;

        List<PortfolioTrade> allTrades = new ArrayList<>();
        List<Double> equityCurve = new ArrayList<>();

        LocalDate lastRebalance = null;

        for (LocalDate date : data.getTradingDates()) {
            Map<String, Double> prices = data.getPricesAt(date);
            if (prices.isEmpty()) continue;

            double equity = portfolio.getTotalEquity(prices);
            portfolio.updatePeakEquity(equity);
            equityCurve.add(equity);

            if (guard != null && guard.isTriggered(equity, portfolio.getPeakEquity())) {
                continue;
            }

            boolean shouldRebalance = config.rebalanceSchedule().shouldRebalance(date, lastRebalance);
            if (shouldRebalance) {
                List<PortfolioOrder> orders = strategy.generateRebalanceOrders(
                        portfolio, prices, date, config, data);
                executeOrders(portfolio, orders, prices, date, allTrades);
                lastRebalance = date;
            }
        }

        PortfolioResult.PortfolioMetrics metrics = PortfolioResult.PortfolioMetrics.from(
                allTrades, equityCurve, config.initialCapital());
        return new PortfolioResult(allTrades, equityCurve, metrics, config);
    }

    private void executeOrders(Portfolio portfolio, List<PortfolioOrder> orders,
                               Map<String, Double> prices, LocalDate date, List<PortfolioTrade> trades) {
        List<PortfolioOrder> sells = orders.stream().filter(o -> o.type() == PortfolioOrder.OrderType.SELL).toList();
        List<PortfolioOrder> buys = orders.stream().filter(o -> o.type() == PortfolioOrder.OrderType.BUY).toList();
        for (PortfolioOrder ord : sells) {
            if (!checkConstraints(portfolio, ord, prices)) continue;
            executeOrder(portfolio, ord, prices, date, trades);
        }
        for (PortfolioOrder ord : buys) {
            if (!checkConstraints(portfolio, ord, prices)) continue;
            executeOrder(portfolio, ord, prices, date, trades);
        }
    }

    private boolean checkConstraints(Portfolio portfolio, PortfolioOrder ord, Map<String, Double> prices) {
        double equity = portfolio.getTotalEquity(prices);
        if (ord.type() == PortfolioOrder.OrderType.BUY) {
            if (portfolio.getPositionCount() >= config.maxPositions()
                    && portfolio.getPosition(ord.symbol()) == null) return false;
            double cost = ord.quantity() * ord.executedPrice() + ord.fee();
            if (cost > portfolio.getAvailableCash()) return false;
            double newWeight = cost / equity * 100;
            if (newWeight > config.maxSymbolWeightPct()) return false;
            String sector = data.getSector(ord.symbol());
            double sectorWeight = portfolio.getSectorWeight(sector, prices, equity);
            if (sectorWeight + newWeight > config.getMaxSectorWeight(sector)) return false;
        }
        return true;
    }

    private void executeOrder(Portfolio portfolio, PortfolioOrder ord,
                              Map<String, Double> prices, LocalDate date, List<PortfolioTrade> trades) {
        double price = ord.executedPrice();
        double amount = ord.quantity() * price;
        double fee = ord.fee();
        LocalDateTime ts = ord.timestamp();

        if (ord.type() == PortfolioOrder.OrderType.BUY) {
            double cost = amount + fee;
            portfolio.deductCash(cost);
            PortfolioPosition pos = portfolio.getPosition(ord.symbol());
            if (pos == null) {
                PortfolioPosition newPos = new PortfolioPosition(
                        ord.symbol(), data.getSector(ord.symbol()),
                        ord.quantity(), price, ts, ord, null, null);
                portfolio.addPosition(newPos);
            } else {
                pos.addQuantity(ord.quantity(), price);
            }
        } else {
            PortfolioPosition pos = portfolio.getPosition(ord.symbol());
            if (pos == null) return;
            double proceeds = amount - fee;
            portfolio.addCash(proceeds);

            if (ord.quantity() >= pos.getQuantity()) {
                double pnl = proceeds - pos.getQuantity() * pos.getEntryPrice() - pos.getEntryOrder().fee() - fee;
                double returnPct = pos.getEntryPrice() > 0
                        ? (pnl / (pos.getQuantity() * pos.getEntryPrice())) * 100 : 0;
                PortfolioOrder exitOrd = PortfolioOrder.sell(ord.symbol(), pos.getQuantity(), price, fee, ts);
                trades.add(new PortfolioTrade(ord.symbol(), pos.getEntryOrder(), exitOrd,
                        pos.getQuantity(), pnl, returnPct, pos.getEntryTime(), ts));
                portfolio.removePosition(ord.symbol());
            } else {
                pos.reduceQuantity(ord.quantity());
                double pnl = proceeds - ord.quantity() * pos.getEntryPrice() - fee;
                double returnPct = pos.getEntryPrice() > 0 ? (pnl / (ord.quantity() * pos.getEntryPrice())) * 100 : 0;
                PortfolioOrder exitOrd = PortfolioOrder.sell(ord.symbol(), ord.quantity(), price, fee, ts);
                trades.add(new PortfolioTrade(ord.symbol(), pos.getEntryOrder(), exitOrd,
                        ord.quantity(), pnl, returnPct, pos.getEntryTime(), ts));
            }
        }
    }
}
