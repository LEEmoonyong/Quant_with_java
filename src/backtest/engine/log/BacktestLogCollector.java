package backtest.engine.log;

import backtest.engine.Bar;
import backtest.engine.Order;
import backtest.engine.Trade;
import backtest.engine.event.*;
import backtest.engine.log.AssetChangeLog.AssetChangeReason;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 이벤트 구독 기반 디버그 로그 수집기.
 * EventBus에 구독하여 BacktestDebugLog 생성.
 */
public class BacktestLogCollector {

    private final BacktestDebugLog log;
    private final String strategyName;

    private int currentBarIndex = -1;
    private LocalDateTime currentBarTimestamp;
    private DecisionTrace lastEntryDecision;
    private DecisionTrace lastExitDecision;
    private PositionSizeCalcLog lastPositionSizeCalc;
    private final List<ExecutionTrace> currentTradeExecutions = new ArrayList<>();
    private final List<AssetChangeLog> currentTradeAssetChanges = new ArrayList<>();

    public BacktestLogCollector(String strategyName) {
        this.strategyName = strategyName;
        this.log = new BacktestDebugLog(strategyName, LocalDateTime.now());
    }

    /**
     * EventBus에 리스너 등록.
     */
    public void attach(backtest.engine.event.EventBus eventBus) {
        eventBus.subscribe(OnBarEvent.class, this::onBar);
        eventBus.subscribe(OnSignalEvent.class, this::onSignal);
        eventBus.subscribe(OnDecisionEvent.class, this::onDecision);
        eventBus.subscribe(OnOrderSubmittedEvent.class, this::onOrderSubmitted);
        eventBus.subscribe(OnOrderFilledEvent.class, this::onOrderFilled);
        eventBus.subscribe(OnOrderRejectedEvent.class, this::onOrderRejected);
        eventBus.subscribe(OnPositionSizeCalculatedEvent.class, this::onPositionSizeCalculated);
        eventBus.subscribe(OnPositionOpenedEvent.class, this::onPositionOpened);
        eventBus.subscribe(OnPositionClosedEvent.class, this::onPositionClosed);
        eventBus.subscribe(OnAssetChangeEvent.class, this::onAssetChange);
        eventBus.subscribe(OnPortfolioUpdatedEvent.class, this::onPortfolioUpdated);
        eventBus.subscribe(OnBacktestFinishedEvent.class, this::onBacktestFinished);
    }

    private void onBar(OnBarEvent e) {
        currentBarIndex = e.barIndex();
        currentBarTimestamp = e.bar().timestamp();
    }

    private void onSignal(OnSignalEvent e) {
        log.addSignal(SignalLog.from(currentBarIndex, currentBarTimestamp, e.signal()));
    }

    private void onDecision(OnDecisionEvent e) {
        log.addDecision(e.decision());
        if (e.decision().decisionType() == DecisionTrace.DecisionType.ENTRY_LONG
                || e.decision().decisionType() == DecisionTrace.DecisionType.ENTRY_SHORT) {
            lastEntryDecision = e.decision();
        } else {
            lastExitDecision = e.decision();
        }
    }

    private void onOrderSubmitted(OnOrderSubmittedEvent e) {
        log.addExecution(ExecutionTrace.submitted(currentBarIndex, currentBarTimestamp, e.order(), e.isEntry()));
        if (e.isEntry()) {
            currentTradeExecutions.clear();
            currentTradeAssetChanges.clear();
        }
        currentTradeExecutions.add(ExecutionTrace.submitted(currentBarIndex, currentBarTimestamp, e.order(), e.isEntry()));
    }

    private void onOrderFilled(OnOrderFilledEvent e) {
        log.addExecution(ExecutionTrace.filled(currentBarIndex, currentBarTimestamp, e.order(), e.isEntry()));
        currentTradeExecutions.add(ExecutionTrace.filled(currentBarIndex, currentBarTimestamp, e.order(), e.isEntry()));
    }

    private void onOrderRejected(OnOrderRejectedEvent e) {
        log.addOrderRejection(e.rejection());
    }

    private void onPositionSizeCalculated(OnPositionSizeCalculatedEvent e) {
        log.addPositionSizeCalc(e.log());
        lastPositionSizeCalc = e.log();
    }

    private void onPositionOpened(OnPositionOpenedEvent e) {
        // TradeLog는 PositionClosed에서 조립
    }

    private void onPositionClosed(OnPositionClosedEvent e) {
        Trade trade = e.trade();
        int tradeIdx = log.tradeLogs().size();
        TradeLog tradeLog = new TradeLog(tradeIdx, trade, lastEntryDecision, lastExitDecision,
                lastPositionSizeCalc, List.copyOf(currentTradeExecutions), List.copyOf(currentTradeAssetChanges));
        log.addTradeLog(tradeLog);
        currentTradeExecutions.clear();
        currentTradeAssetChanges.clear();
    }

    private void onAssetChange(OnAssetChangeEvent e) {
        log.addAssetChange(e.log());
        currentTradeAssetChanges.add(e.log());
    }

    private void onPortfolioUpdated(OnPortfolioUpdatedEvent e) {
        // 필요 시 활용
    }

    private void onBacktestFinished(OnBacktestFinishedEvent e) {
        log.setEndTime(LocalDateTime.now());
    }

    public BacktestDebugLog getLog() {
        return log;
    }
}
