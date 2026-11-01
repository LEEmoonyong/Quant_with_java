package backtest.engine;

import backtest.engine.bias.BacktestRange;
import backtest.engine.bias.BiasPreventionConfig;
import backtest.engine.bias.TrainTestMetrics;
import backtest.engine.event.*;
import backtest.engine.log.DecisionTrace;
import backtest.engine.execution.ExecutionConfig;
import backtest.engine.execution.ExecutionTiming;
import backtest.engine.execution.SlTpPriority;
import backtest.engine.execution.StopGapHandling;
import backtest.engine.indicator.IndicatorService;
import backtest.engine.margin.MarginAccount;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;

/**
 * 이벤트 기반 백테스트 엔진.
 * EventBus, Strategy, BacktestPortfolio, OrderExecutor 연동.
 */
public class EventDrivenBacktestEngine {

    private final BacktestConfig config;
    private final EventBus eventBus;

    public EventDrivenBacktestEngine(BacktestConfig config) {
        this.config = config;
        this.eventBus = new EventBus();
    }

    /**
     * EventBus를 외부에서 주입 (리스너 등록용).
     */
    public EventDrivenBacktestEngine(BacktestConfig config, EventBus eventBus) {
        this.config = config;
        this.eventBus = eventBus;
    }

    public EventBus eventBus() {
        return eventBus;
    }

    public BacktestResult run(Strategy strategy, List<Bar> bars) {
        return run(strategy, bars, new IndicatorService(), null, null);
    }

    public BacktestResult run(Strategy strategy, List<Bar> bars, IndicatorService indicatorService) {
        return run(strategy, bars, indicatorService, null, null);
    }

    public BacktestResult run(Strategy strategy, List<Bar> bars, IndicatorService indicatorService,
                              BacktestRange range, List<BarMetadata> barMetadata) {
        return run(strategy, bars, indicatorService, range, barMetadata, null);
    }

    /**
     * @param skipBar null 가능. skipBar.test(i)==true 이면 해당 바에서 신호/주문 생략(거래정지 시뮬레이션).
     */
    public BacktestResult run(Strategy strategy, List<Bar> bars, IndicatorService indicatorService,
                              BacktestRange range, List<BarMetadata> barMetadata, IntPredicate skipBar) {
        if (bars == null || bars.size() < 2) {
            throw new IllegalArgumentException("데이터는 최소 2개 이상이어야 합니다.");
        }
        if (indicatorService == null) indicatorService = new IndicatorService();
        BacktestRange r = range != null ? range : BacktestRange.full(bars.size());
        BiasPreventionConfig bias = config.biasPrevention();

        double feeRate = config.feeRate();
        double borrowFeeRate = config.borrowFeeRateAnnual() / 365.0;
        boolean useNextBarOpen = bias.executionTiming() == ExecutionTiming.NEXT_BAR_OPEN;
        ExecutionConfig exec = config.executionConfig();

        MarginAccount margin = new MarginAccount(
                config.initialCapital(), config.leverage(),
                config.maintenanceMarginRate(), config.liquidationMarginLevel());

        BacktestPortfolio portfolio = new BacktestPortfolio(margin, eventBus);
        OrderExecutor executor = new OrderExecutor(feeRate, config.slippageRate(), eventBus, exec);

        int start = Math.max(1, r.startIndex());
        int end = Math.min(bars.size() - 1, r.endIndex());

        StrategySignal pendingEntry = null;
        StrategySignal pendingExit = null;

        for (int i = start; i <= end; i++) {
            Bar bar = bars.get(i);
            Position position = portfolio.getCurrentPosition();
            double currentPrice = bar.close();
            List<Position> posList = position != null ? List.of(position) : List.of();
            double equity = portfolio.getEquity(currentPrice);
            if (position != null) portfolio.updatePeakEquity(equity);

            boolean isLastBar = (i == end);
            boolean isDelistBar = barMetadata != null && i < barMetadata.size() && barMetadata.get(i).isLastBar();

            executor.setBarIndexForLog(i);
            portfolio.setBarIndexForLog(i);

            eventBus.publish(new OnBarEvent(bar, i, isLastBar));

            boolean barSkipped = skipBar != null && skipBar.test(i);

            StrategyContext ctx = new StrategyContext(bars, i, position, margin.getCash(), equity,
                    indicatorService, bias.enforceLookAheadGuard());

            // 1. 대기 중 진입 체결 (next-bar-open)
            if (!barSkipped && useNextBarOpen && pendingEntry != null && position == null && !isLastBar) {
                double fp = bar.open();
                boolean isLong = pendingEntry.signal() == Signal.BUY && !pendingEntry.isShortSignal();
                eventBus.publish(new backtest.engine.event.OnDecisionEvent(isLong ? DecisionTrace.entryLong(i, bar.timestamp()) : DecisionTrace.entryShort(i, bar.timestamp())));
                Order ord = executor.executeEntry(pendingEntry, bar, fp, margin.getCash(), bias.volumeFillLimitPct());
                if (ord != null) position = portfolio.getCurrentPosition();
                pendingEntry = null;
            }
            // 2. 대기 중 청산 체결
            if (!barSkipped && useNextBarOpen && pendingExit != null && position != null && !isLastBar) {
                eventBus.publish(new backtest.engine.event.OnDecisionEvent(DecisionTrace.exitSignal(i, bar.timestamp())));
                executor.executeExit(position, bar.open(), bar);
                position = null;
                pendingExit = null;
            }

            if (position != null) {
                portfolio.addBorrowFeeToPosition(position.getNotionalValue(currentPrice) * borrowFeeRate);

                boolean exitSl = position.isStopLossHit(bar.low(), bar.high());
                boolean exitTp = position.isTakeProfitHit(bar.low(), bar.high());
                boolean forceDelist = isDelistBar && bias.delistHandling() == BiasPreventionConfig.DelistHandling.FORCE_EXIT_AT_CLOSE;

                boolean useSl = resolveSlTpPriority(exec.slTpPriority(), exitSl, exitTp, position, bar);

                if (margin.isLiquidated(posList, currentPrice) || forceDelist) {
                    eventBus.publish(new backtest.engine.event.OnDecisionEvent(forceDelist ? DecisionTrace.exitForceDelist(i, bar.timestamp()) : DecisionTrace.exitLiquidation(i, bar.timestamp())));
                    double exitPrice = forceDelist ? bar.close() : currentPrice;
                    executor.executeExit(position, exitPrice, bar);
                    position = null;
                } else if (exitSl || exitTp) {
                    String detail = useSl ? "barLow=" + bar.low() + " barHigh=" + bar.high() + " sl=" + position.getStopLossPrice()
                            : "barLow=" + bar.low() + " barHigh=" + bar.high() + " tp=" + position.getTakeProfitPrice();
                    eventBus.publish(new backtest.engine.event.OnDecisionEvent(useSl ? DecisionTrace.exitStopLoss(i, bar.timestamp(), detail) : DecisionTrace.exitTakeProfit(i, bar.timestamp(), detail)));
                    double exitPrice = resolveStopExitPrice(position, useSl, bar, exec.stopGapHandling());
                    executor.executeExit(position, exitPrice, bar);
                    position = null;
                } else if (!barSkipped) {
                    StrategySignal sig = strategy.getSignal(ctx);
                    eventBus.publish(new OnSignalEvent(sig, i));
                    boolean shouldExit = position.isLong() && sig.signal() == Signal.SELL
                            || position.isShort() && sig.signal() == Signal.COVER;
                    if (shouldExit) {
                        eventBus.publish(new backtest.engine.event.OnDecisionEvent(DecisionTrace.exitSignal(i, bar.timestamp())));
                        if (useNextBarOpen && !isLastBar) {
                            pendingExit = sig;
                        } else {
                            executor.executeExit(position, currentPrice, bar);
                            position = null;
                        }
                    }
                }
            } else if (!barSkipped) {
                StrategySignal sig = strategy.getSignal(ctx);
                eventBus.publish(new OnSignalEvent(sig, i));
                boolean openLong = sig.signal() == Signal.BUY && !sig.isShortSignal();
                boolean openShort = sig.signal() == Signal.SHORT || (sig.signal() == Signal.BUY && sig.isShortSignal());

                if (openLong || openShort) {
                    eventBus.publish(new backtest.engine.event.OnDecisionEvent(openLong ? DecisionTrace.entryLong(i, bar.timestamp()) : DecisionTrace.entryShort(i, bar.timestamp())));
                    if (useNextBarOpen && !isLastBar) {
                        pendingEntry = sig;
                    } else {
                        double fp = bar.close();
                        Order ord = executor.executeEntry(sig, bar, fp, margin.getCash(), bias.volumeFillLimitPct());
                        if (ord != null) position = portfolio.getCurrentPosition();
                    }
                }
            }

            posList = portfolio.getCurrentPosition() != null ? List.of(portfolio.getCurrentPosition()) : List.of();
            equity = portfolio.getEquity(bar.close());
            portfolio.recordEquity(equity);
        }

        List<Bar> barsUsed = bars.subList(start, end + 1);
        PerformanceMetrics metrics = PerformanceMetrics.from(
                portfolio.getTrades(), portfolio.getEquityCurve(), config.initialCapital(), barsUsed);

        TrainTestMetrics trainTest = null;
        if (r.hasTestRange() && r.trainEndIndex() != null) {
            int trainEndIdx = r.trainEndIndex();
            LocalDateTime cutoff = bars.get(Math.min(trainEndIdx, bars.size() - 1)).timestamp();
            List<Double> eq = portfolio.getEquityCurve();
            int trainEquityLen = trainEndIdx - start + 2;
            List<Double> trainEquity = eq.subList(0, Math.min(trainEquityLen, eq.size()));
            List<Double> testEquity = trainEquityLen < eq.size()
                    ? eq.subList(trainEquityLen - 1, eq.size())
                    : List.of(eq.get(eq.size() - 1));
            double testInitialCapital = trainEquity.isEmpty() ? config.initialCapital()
                    : trainEquity.get(trainEquity.size() - 1);

            PerformanceMetrics trainMetrics = PerformanceMetrics.fromFilteredByExitTime(
                    portfolio.getTrades(), trainEquity, config.initialCapital(), t -> !t.isAfter(cutoff));
            PerformanceMetrics testMetrics = PerformanceMetrics.fromFilteredByExitTime(
                    portfolio.getTrades(), testEquity, testInitialCapital, t -> t.isAfter(cutoff));
            trainTest = new TrainTestMetrics(trainMetrics, testMetrics);
        }

        BacktestResult result = new BacktestResult(
                portfolio.getTrades(), portfolio.getOrders(),
                portfolio.getEquityCurve(), metrics, config, trainTest, barsUsed);

        eventBus.publish(new OnBacktestFinishedEvent(result));
        return result;
    }

    private boolean resolveSlTpPriority(SlTpPriority priority, boolean exitSl, boolean exitTp,
                                        Position position, Bar bar) {
        if (!exitSl && !exitTp) return false;
        if (exitSl && !exitTp) return true;
        if (!exitSl && exitTp) return false;
        return switch (priority) {
            case STOP_FIRST -> true;
            case TAKE_PROFIT_FIRST -> false;
            case OPEN_PROXIMITY -> {
                Double sl = position.getStopLossPrice();
                Double tp = position.getTakeProfitPrice();
                if (sl == null || tp == null) yield true;
                double distSl = Math.abs(bar.open() - sl);
                double distTp = Math.abs(bar.open() - tp);
                yield distSl <= distTp;
            }
        };
    }

    private double resolveStopExitPrice(Position position, boolean useSl, Bar bar, StopGapHandling gapHandling) {
        double targetPrice = useSl
                ? (position.getStopLossPrice() != null ? position.getStopLossPrice() : bar.close())
                : (position.getTakeProfitPrice() != null ? position.getTakeProfitPrice() : bar.close());

        if (gapHandling != StopGapHandling.OPEN_OR_WORSE || !useSl) return targetPrice;

        double open = bar.open();
        if (position.isLong()) {
            if (position.getStopLossPrice() != null && open < position.getStopLossPrice())
                return open;
        } else {
            if (position.getStopLossPrice() != null && open > position.getStopLossPrice())
                return open;
        }
        return targetPrice;
    }
}
