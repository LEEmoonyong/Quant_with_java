package backtest.engine;

import backtest.engine.bias.BacktestRange;
import backtest.engine.bias.BiasPreventionConfig;
import backtest.engine.bias.TrainTestMetrics;
import backtest.engine.execution.ExecutionTiming;
import backtest.engine.execution.ExecutionConfig;
import backtest.engine.execution.SlTpPriority;
import backtest.engine.execution.StopGapHandling;
import backtest.engine.sizing.PositionSizingContext;
import backtest.engine.sizing.PositionSizingStrategy;
import backtest.engine.indicator.IndicatorService;
import backtest.engine.margin.MarginAccount;
import backtest.engine.risk.RiskContext;
import backtest.engine.risk.RiskEngine;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * OHLCV 시계열 기반 백테스트 엔진.
 * 롱/숏, 레버리지, 증거금, 차입비용, 편향 방지 지원.
 */
public class BacktestEngine {

    private final BacktestConfig config;

    /** 기업가치 규칙(PER 등)용 재무 데이터. 미설정 시 해당 규칙은 항상 미충족 처리된다. */
    private backtest.engine.data.ValuationLookup valuationLookup;

    public BacktestEngine(BacktestConfig config) {
        this.config = config;
    }

    /**
     * 기업가치 지표 조회기를 주입한다. 종목별로 달라지므로 실행 직전에 설정한다.
     */
    public BacktestEngine withValuationLookup(backtest.engine.data.ValuationLookup lookup) {
        this.valuationLookup = lookup;
        return this;
    }

    public BacktestResult run(Strategy strategy, List<Bar> bars) {
        return run(strategy, bars, new IndicatorService(), null, null);
    }

    public BacktestResult run(Strategy strategy, List<Bar> bars, IndicatorService indicatorService) {
        return run(strategy, bars, indicatorService, null, null);
    }

    /**
     * 편향 방지 옵션 포함 실행.
     *
     * @param range  null이면 전체 구간. Train/test 분할 시 사용.
     * @param barMetadata null이면 상장폐지 미처리. indices가 bars와 1:1 매칭.
     */
    public BacktestResult run(Strategy strategy, List<Bar> bars, IndicatorService indicatorService,
                              BacktestRange range, List<BarMetadata> barMetadata) {
        return run(strategy, bars, indicatorService, range, barMetadata, null);
    }

    /**
     * RiskEngine 연동. allowEntry/shouldForceExit/circuitBreaker 적용.
     */
    public BacktestResult run(Strategy strategy, List<Bar> bars, IndicatorService indicatorService,
                              BacktestRange range, List<BarMetadata> barMetadata, RiskEngine riskEngine) {
        if (bars == null || bars.size() < 2) {
            throw new IllegalArgumentException("데이터는 최소 2개 이상이어야 합니다.");
        }
        if (indicatorService == null) indicatorService = new IndicatorService();
        BacktestRange r = range != null ? range : BacktestRange.full(bars.size());
        BiasPreventionConfig bias = config.biasPrevention();

        List<Trade> trades = new ArrayList<>();
        List<Order> orders = new ArrayList<>();
        List<ExitMeta> exitMetas = new ArrayList<>();
        List<Double> equityCurve = new ArrayList<>();

        MarginAccount margin = new MarginAccount(
                config.initialCapital(), config.leverage(),
                config.maintenanceMarginRate(), config.liquidationMarginLevel());
        Position position = null;
        StrategySignal pendingEntry = null;
        StrategySignal pendingExit = null;

        double feeRate = config.feeRate();
        double borrowFeeRate = config.borrowFeeRateAnnual() / 365.0;

        equityCurve.add(margin.getCash());

        int start = Math.max(1, r.startIndex());
        int end = Math.min(bars.size() - 1, r.endIndex());
        int warmupBars = config.warmupBars();
        boolean useNextBarOpen = bias.executionTiming() == ExecutionTiming.NEXT_BAR_OPEN;
        PositionSizingStrategy effectiveSizing = config.effectivePositionSizing(strategy);

        int signalCountEntry = 0;
        int signalCountExit = 0;
        int skippedSignalsByWarmup = 0;
        int skippedSignalsByCapital = 0;
        int rawEntrySignalCount = 0;
        int rawExitSignalCount = 0;
        List<EntryAttemptResult> rejectedEntryAttempts = new ArrayList<>();

        for (int i = start; i <= end; i++) {
            Bar bar = bars.get(i);
            double currentPrice = bar.close();
            List<Position> posList = position != null ? List.of(position) : List.of();

            double equity = margin.getEquity(posList, currentPrice);
            if (position != null) margin.updatePeakEquity(equity);

            boolean isLastBar = (i == end);
            boolean isDelistBar = barMetadata != null && i < barMetadata.size()
                    && barMetadata.get(i).isLastBar();
            boolean enforceLookAhead = bias.enforceLookAheadGuard();

            StrategyContext ctx = new StrategyContext(bars, i, position, margin.getCash(), equity,
                    indicatorService, enforceLookAhead, valuationLookup);

            if (useNextBarOpen && pendingEntry != null && position == null && !isLastBar) {
                if (i < start + warmupBars) {
                    skippedSignalsByWarmup++;
                    pendingEntry = null;
                } else {
                    boolean allowEntry = riskEngine == null || riskEngine.allowEntry(buildRiskContext(bars, i, position, trades, equityCurve));
                    if (allowEntry && !(riskEngine != null && riskEngine.isCircuitBreakerTripped())) {
                        Bar fillBar = bars.get(i);
                        double fp = fillBar.open();
                        if (fp <= 0) fp = fillBar.close();
                        if (fp <= 0) { pendingEntry = null; continue; }
                        ExecutionConfig exec = config.executionConfig();
                        if (pendingEntry.signal() == Signal.BUY && !pendingEntry.isShortSignal()) {
                            position = executeLongEntry(margin, bars, i, fillBar, fp, pendingEntry, feeRate, exec,
                                    bias.volumeFillLimitPct(), effectiveSizing, indicatorService, equity, orders, rejectedEntryAttempts);
                            if (position != null) signalCountEntry++;
                            else skippedSignalsByCapital++;
                        } else if (pendingEntry.signal() == Signal.SHORT || pendingEntry.isShortSignal()) {
                            position = executeShortEntry(margin, bars, i, fillBar, fp, pendingEntry, feeRate, exec,
                                    bias.volumeFillLimitPct(), effectiveSizing, indicatorService, equity, orders);
                            if (position != null) signalCountEntry++;
                            else skippedSignalsByCapital++;
                        }
                    }
                    pendingEntry = null;
                }
            }
            if (useNextBarOpen && pendingExit != null && position != null && !isLastBar) {
                Bar fillBar = bars.get(i);
                double execPrice = fillBar.open();
                executeExit(position, execPrice, fillBar, feeRate, config.executionConfig(), orders, trades, margin, ExitMeta.EXIT_RULE, i, exitMetas, false);
                signalCountExit++;
                position = null;
                pendingExit = null;
            }

            if (position != null) {
                position.addBorrowFee(position.getNotionalValue(currentPrice) * borrowFeeRate);
                position.updateBar(bar.high(), bar.low());

                boolean exitSl = position.isStopLossHit(bar.low(), bar.high());
                boolean exitTp = position.isTakeProfitHit(bar.low(), bar.high());
                boolean exitTrailing = position.isTrailingStopHit(bar.low(), bar.high());
                boolean forceDelist = isDelistBar && bias.delistHandling() == BiasPreventionConfig.DelistHandling.FORCE_EXIT_AT_CLOSE;

                ExecutionConfig exec = config.executionConfig();

                boolean useSl = resolveSlTpPriority(exec.slTpPriority(), exitSl, exitTp, position, bar);
                String riskExitReason = null;
                double riskExitPrice = 0;
                if (exitTrailing && !exitSl && !exitTp) {
                    riskExitReason = ExitMeta.TRAILING_STOP;
                    riskExitPrice = position.getTrailingStopPrice() != null ? position.getTrailingStopPrice() : bar.close();
                } else if (exitSl || exitTp) {
                    riskExitReason = useSl ? ExitMeta.STOP_LOSS : ExitMeta.TAKE_PROFIT;
                    riskExitPrice = resolveStopExitPrice(position, useSl, bar, exec.stopGapHandling());
                }

                boolean forceRiskExit = riskEngine != null && riskEngine.shouldForceExit(buildRiskContext(bars, i, position, trades, equityCurve));
                if (margin.isLiquidated(posList, currentPrice) || forceDelist || forceRiskExit) {
                    double exitPrice = forceDelist ? bar.close() : currentPrice;
                    String reason = forceDelist ? ExitMeta.END_OF_TEST : (forceRiskExit ? ExitMeta.EXIT_RULE : ExitMeta.END_OF_TEST);
                    executeExit(position, exitPrice, bar, feeRate, exec, orders, trades, margin, reason, i, exitMetas, false);
                    position = null;
                } else if (riskExitReason != null) {
                    executeExit(position, riskExitPrice, bar, feeRate, exec, orders, trades, margin, riskExitReason, i, exitMetas, false);
                    position = null;
                } else {
                    StrategySignal sig = strategy.getSignal(ctx);
                    boolean shouldExit = position.isLong() && sig.signal() == Signal.SELL
                            || position.isShort() && sig.signal() == Signal.COVER;
                    if (shouldExit) {
                        rawExitSignalCount++;
                        if (useNextBarOpen && !isLastBar) {
                            pendingExit = sig;
                        } else {
                            executeExit(position, currentPrice, bar, feeRate, exec, orders, trades, margin, ExitMeta.EXIT_RULE, i, exitMetas, false);
                            signalCountExit++;
                            position = null;
                        }
                    }
                }
            } else {
                StrategySignal sig = strategy.getSignal(ctx);
                boolean openLong = sig.signal() == Signal.BUY && !sig.isShortSignal();
                boolean openShort = sig.signal() == Signal.SHORT || (sig.signal() == Signal.BUY && sig.isShortSignal());

                if (openLong || openShort) {
                    rawEntrySignalCount++;
                    if (i < start + warmupBars) {
                        skippedSignalsByWarmup++;
                    } else {
                        boolean allowEntry = riskEngine == null || riskEngine.allowEntry(buildRiskContext(bars, i, position, trades, equityCurve));
                        boolean circuitOk = riskEngine == null || !riskEngine.isCircuitBreakerTripped();
                        if (allowEntry && circuitOk) {
                            if (useNextBarOpen && !isLastBar) {
                                pendingEntry = sig;
                            } else {
                                double fp = bar.close();
                                if (fp <= 0) fp = bar.open();
                                if (fp > 0) {
                                    ExecutionConfig exec = config.executionConfig();
                                    if (openLong) {
                                        position = executeLongEntry(margin, bars, i, bar, fp, sig, feeRate, exec,
                                                bias.volumeFillLimitPct(), effectiveSizing, indicatorService, equity, orders, rejectedEntryAttempts);
                                        if (position != null) signalCountEntry++;
                                        else skippedSignalsByCapital++;
                                    } else if (openShort) {
                                        position = executeShortEntry(margin, bars, i, bar, fp, sig, feeRate, exec,
                                                bias.volumeFillLimitPct(), effectiveSizing, indicatorService, equity, orders);
                                        if (position != null) signalCountEntry++;
                                        else skippedSignalsByCapital++;
                                    }
                                } else {
                                    skippedSignalsByCapital++;
                                }
                            }
                        }
                    }
                }
            }

            posList = position != null ? List.of(position) : List.of();
            equity = margin.getEquity(posList, bar.close());
            equityCurve.add(equity);
        }

        // 미결 포지션 처리 (중요)
        // - 수정 전: 전체 구간(end==bars.size()-1)에서만 END_OF_TEST로 청산.
        //   train/test 부분구간 실행 또는 range가 전체가 아닌 경우에는 미결 포지션이 남아
        //   거래 내역/지표/월별 수익률/차트 표시가 불완전해질 수 있었음.
        // - 수정 후: 실행이 끝나는 "마지막 사용 봉(end)" 기준으로, 포지션이 남아있으면 마지막 봉 종가로 강제 청산(FORCE_CLOSE).
        //   그리고 강제 청산으로 인해 변경된 현금(수수료/세금 등)을 반영하도록 equityCurve 마지막 값을 갱신한다.
        if (position != null) {
            Bar lastBar = bars.get(end);
            double exitPrice = lastBar.close();
            executeExit(position, exitPrice, lastBar, feeRate, config.executionConfig(),
                    orders, trades, margin, ExitMeta.FORCE_CLOSE, end, exitMetas, true);
            position = null;
            // 강제 청산 후 최종 현금/세금/수수료가 반영된 equity로 마지막 포인트를 덮어쓴다.
            if (!equityCurve.isEmpty()) {
                equityCurve.set(equityCurve.size() - 1, margin.getCash());
            }
        }

        List<Bar> barsUsed = bars.subList(start, end + 1);
        PerformanceMetrics metrics = PerformanceMetrics.from(
                trades, equityCurve, config.initialCapital(), barsUsed);

        TrainTestMetrics trainTest = null;
        if (r.hasTestRange() && r.trainEndIndex() != null) {
            int trainEndIdx = r.trainEndIndex();
            LocalDateTime cutoff = bars.get(Math.min(trainEndIdx, bars.size() - 1)).timestamp();
            int trainEquityLen = trainEndIdx - start + 2;
            List<Double> trainEquity = equityCurve.subList(0, Math.min(trainEquityLen, equityCurve.size()));
            List<Double> testEquity = trainEquityLen < equityCurve.size()
                    ? equityCurve.subList(trainEquityLen - 1, equityCurve.size())
                    : List.of(equityCurve.get(equityCurve.size() - 1));
            double testInitialCapital = trainEquity.isEmpty() ? config.initialCapital()
                    : trainEquity.get(trainEquity.size() - 1);

            PerformanceMetrics trainMetrics = PerformanceMetrics.fromFilteredByExitTime(
                    trades, trainEquity, config.initialCapital(), t -> !t.isAfter(cutoff));
            PerformanceMetrics testMetrics = PerformanceMetrics.fromFilteredByExitTime(
                    trades, testEquity, testInitialCapital, t -> t.isAfter(cutoff));
            trainTest = new TrainTestMetrics(trainMetrics, testMetrics);
        }

        return new BacktestResult(trades, orders, equityCurve, metrics, config, trainTest, barsUsed, exitMetas,
                signalCountEntry, signalCountExit, skippedSignalsByWarmup, skippedSignalsByCapital,
                rawEntrySignalCount, rawExitSignalCount, rejectedEntryAttempts);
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

    private Position executeLongEntry(MarginAccount margin, List<Bar> bars, int barIndex, Bar fillBar, double fillPrice,
                                     StrategySignal sig, double feeRate, ExecutionConfig exec,
                                     double volumeFillLimitPct, PositionSizingStrategy sizing,
                                     IndicatorService indicatorService, double equity, List<Order> orders,
                                     List<EntryAttemptResult> rejectedOut) {
        if (fillPrice <= 0) fillPrice = fillBar.close();
        if (fillPrice <= 0) {
            if (rejectedOut != null) {
                rejectedOut.add(EntryAttemptResult.rejected("INVALID_FILL_PRICE", "체결가가 0 이하여서 진입 불가",
                        fillBar.timestamp(), fillPrice, margin.getCash(), config.positionSizingMode(), config.positionSizeValue(),
                        0, 0, 0, 0));
            }
            return null;
        }
        PositionSizingContext sizingCtx = PositionSizingContext.builder()
                .bars(bars)
                .barIndex(barIndex)
                .fillPrice(fillPrice)
                .cash(margin.getCash())
                .equity(equity)
                .stopLossPct(sig.stopLossPct())
                .takeProfitPct(sig.takeProfitPct())
                .isShort(false)
                .initialCapital(config.initialCapital())
                .maxLossPctPerAccount(config.maxLossPctPerAccount())
                .indicatorService(indicatorService)
                .build();
        double maxQtyBySizing = sizing.calculateQuantity(sizingCtx);
        double maxQtyByVolume = exec.volumeFillModel().fillableQuantity(fillBar, maxQtyBySizing, volumeFillLimitPct);
        double cash = margin.getCash();
        double slippageRate = config.slippageRate();
        double perShareCost = fillPrice * (1 + slippageRate) * (1 + feeRate);
        double maxQtyByCash = (cash > 0 && perShareCost > 0) ? Math.floor(cash / perShareCost) : 0;
        if (maxQtyByCash <= 0 && cash >= perShareCost) maxQtyByCash = 1;
        double maxQty = Math.min(Math.min(maxQtyBySizing, maxQtyByVolume), maxQtyByCash);
        if (maxQty <= 0) {
            if (rejectedOut != null) {
                String reason = cash <= 0 ? "INVALID_INITIAL_CAPITAL" : (perShareCost <= 0 ? "INVALID_FILL_PRICE" : "INSUFFICIENT_CAPITAL_FOR_MINIMUM_UNIT");
                String explanation = cash <= 0 ? "가용 자본이 0입니다." : "수수료·슬리피지 반영 후 1주 매수 비용이 가용 자본을 초과합니다.";
                rejectedOut.add(EntryAttemptResult.rejected(reason, explanation,
                        fillBar.timestamp(), fillPrice, cash, config.positionSizingMode(), config.positionSizeValue(),
                        0, 0, 0, perShareCost));
            }
            return null;
        }

        double execPrice = exec.slippageModel().apply(fillBar, true, maxQty, fillPrice);
        double fee = maxQty * execPrice * feeRate;
        double cost = maxQty * execPrice + fee;
        if (cost > margin.getCash()) {
            if (rejectedOut != null) {
                rejectedOut.add(EntryAttemptResult.rejected("COST_EXCEEDS_CASH",
                        "예상 총비용(가격·수수료)이 가용 자본을 초과합니다. 수수료·슬리피지를 반영한 수량으로 재계산됩니다.",
                        fillBar.timestamp(), fillPrice, cash, config.positionSizingMode(), config.positionSizeValue(),
                        maxQty, maxQty * execPrice, fee, cost));
            }
            return null;
        }

        Order order = new Order(Order.OrderType.BUY, maxQty, fillPrice, execPrice, fee, fillBar.timestamp(), false);
        orders.add(order);

        Double sl = sig.hasStopLoss() ? execPrice * (1 - sig.stopLossPct()) : null;
        Double tp = sig.hasTakeProfit() ? execPrice * (1 + sig.takeProfitPct()) : null;
        Double trailingPct = sig.hasTrailingStop() ? sig.trailingStopPct() : null;
        margin.deductCash(cost);
        return new Position(PositionSide.LONG, maxQty, execPrice, fillBar.timestamp(), order, sl, tp, barIndex, trailingPct);
    }

    private Position executeShortEntry(MarginAccount margin, List<Bar> bars, int barIndex, Bar fillBar, double fillPrice,
                                      StrategySignal sig, double feeRate, ExecutionConfig exec,
                                      double volumeFillLimitPct, PositionSizingStrategy sizing,
                                      IndicatorService indicatorService, double equity, List<Order> orders) {
        if (fillPrice <= 0) fillPrice = fillBar.close();
        if (fillPrice <= 0) return null;
        PositionSizingContext sizingCtx = PositionSizingContext.builder()
                .bars(bars)
                .barIndex(barIndex)
                .fillPrice(fillPrice)
                .cash(margin.getCash())
                .equity(equity)
                .stopLossPct(sig.stopLossPct())
                .takeProfitPct(sig.takeProfitPct())
                .isShort(true)
                .initialCapital(config.initialCapital())
                .maxLossPctPerAccount(config.maxLossPctPerAccount())
                .indicatorService(indicatorService)
                .build();
        double maxQtyBySizing = sizing.calculateQuantity(sizingCtx);
        double maxQtyByVolume = exec.volumeFillModel().fillableQuantity(fillBar, maxQtyBySizing, volumeFillLimitPct);
        double maxQtyByCash = margin.getCash() > 0 ? Long.MAX_VALUE : 0;  // short: cash not direct constraint
        double maxQty = Math.min(maxQtyBySizing, maxQtyByVolume);
        if (maxQty <= 0) return null;

        double execPrice = exec.slippageModel().apply(fillBar, false, maxQty, fillPrice);
        double fee = maxQty * execPrice * feeRate;
        double proceeds = maxQty * execPrice - fee;
        if (proceeds <= 0) return null;

        Order order = new Order(Order.OrderType.SELL, maxQty, fillPrice, execPrice, fee, fillBar.timestamp(), true);
        orders.add(order);
        margin.addCash(proceeds);

        Double sl = sig.hasStopLoss() ? execPrice * (1 + sig.stopLossPct()) : null;
        Double tp = sig.hasTakeProfit() ? execPrice * (1 - sig.takeProfitPct()) : null;
        Double trailingPct = sig.hasTrailingStop() ? sig.trailingStopPct() : null;
        return new Position(PositionSide.SHORT, maxQty, execPrice, fillBar.timestamp(), order, sl, tp, barIndex, trailingPct);
    }

    private void executeExit(Position position, double price, Bar bar,
                             double feeRate, ExecutionConfig exec,
                             List<Order> orders, List<Trade> trades, MarginAccount margin,
                             String exitReason, int currentBarIndex, List<ExitMeta> exitMetas,
                             boolean isForceClose) {
        Order.OrderType exitType = position.isLong() ? Order.OrderType.SELL : Order.OrderType.BUY;
        boolean isBuy = exitType == Order.OrderType.BUY;
        double execPrice = exec.slippageModel().apply(bar, isBuy, position.getQuantity(), price);
        double amount = position.getQuantity() * execPrice;
        double fee = amount * feeRate;

        Order order = new Order(exitType, position.getQuantity(), price, execPrice, fee, bar.timestamp(), position.isShort());
        orders.add(order);

        double pnl;
        if (position.isLong()) {
            double netProceeds = amount - fee;
            pnl = netProceeds - (position.getQuantity() * position.getEntryPrice()) - position.getEntryOrder().fee();
            double tax = (pnl > 0 && config.taxRate() > 0) ? pnl * config.taxRate() : 0;
            margin.addCash(netProceeds - tax);
        } else {
            double coverCost = amount + fee;
            pnl = (position.getQuantity() * position.getEntryPrice()) - amount - position.getEntryOrder().fee()
                    - fee - position.getBorrowFeeAccrued();
            double tax = (pnl > 0 && config.taxRate() > 0) ? pnl * config.taxRate() : 0;
            margin.deductCash(coverCost + tax);
        }

        double returnPct = (pnl / (position.getQuantity() * position.getEntryPrice())) * 100.0;
        double borrowFee = position.getBorrowFeeAccrued();

        trades.add(new Trade(
                position.getEntryOrder(), order, position.getSide(),
                position.getQuantity(), pnl, returnPct, borrowFee,
                position.getEntryTime(), bar.timestamp(),
                isForceClose));

        int barsHeld = position.getEntryBarIndex() >= 0 ? currentBarIndex - position.getEntryBarIndex() : 0;
        exitMetas.add(new ExitMeta(
                exitReason != null ? exitReason : ExitMeta.EXIT_RULE,
                barsHeld,
                position.getMfePct(),
                position.getMaePct()));
    }

    private RiskContext buildRiskContext(List<Bar> bars, int barIndex, Position position,
                                         List<Trade> trades, List<Double> equityCurve) {
        return RiskContext.builder()
                .bars(bars)
                .barIndex(barIndex)
                .position(position)
                .positionCount(position != null ? 1 : 0)
                .trades(trades)
                .equityCurve(equityCurve)
                .initialCapital(config.initialCapital())
                .build();
    }
}
