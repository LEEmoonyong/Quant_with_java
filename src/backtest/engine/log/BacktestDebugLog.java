package backtest.engine.log;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 전략별 디버그 로그. 전체 수집 결과.
 */
public class BacktestDebugLog {

    private final String strategyName;
    private final LocalDateTime startTime;
    private LocalDateTime endTime;

    private final List<SignalLog> signalLogs = new ArrayList<>();
    private final List<DecisionTrace> decisionTraces = new ArrayList<>();
    private final List<ExecutionTrace> executionTraces = new ArrayList<>();
    private final List<PositionSizeCalcLog> positionSizeCalcLogs = new ArrayList<>();
    private final List<OrderRejectionLog> orderRejectionLogs = new ArrayList<>();
    private final List<AssetChangeLog> assetChangeLogs = new ArrayList<>();
    private final List<TradeLog> tradeLogs = new ArrayList<>();

    public BacktestDebugLog(String strategyName, LocalDateTime startTime) {
        this.strategyName = strategyName;
        this.startTime = startTime;
    }

    public void setEndTime(LocalDateTime endTime) {
        this.endTime = endTime;
    }

    public void addSignal(SignalLog log) { signalLogs.add(log); }
    public void addDecision(DecisionTrace trace) { decisionTraces.add(trace); }
    public void addExecution(ExecutionTrace trace) { executionTraces.add(trace); }
    public void addPositionSizeCalc(PositionSizeCalcLog log) { positionSizeCalcLogs.add(log); }
    public void addOrderRejection(OrderRejectionLog log) { orderRejectionLogs.add(log); }
    public void addAssetChange(AssetChangeLog log) { assetChangeLogs.add(log); }
    public void addTradeLog(TradeLog log) { tradeLogs.add(log); }

    public String strategyName() { return strategyName; }
    public LocalDateTime startTime() { return startTime; }
    public LocalDateTime endTime() { return endTime; }
    public List<SignalLog> signalLogs() { return Collections.unmodifiableList(signalLogs); }
    public List<DecisionTrace> decisionTraces() { return Collections.unmodifiableList(decisionTraces); }
    public List<ExecutionTrace> executionTraces() { return Collections.unmodifiableList(executionTraces); }
    public List<PositionSizeCalcLog> positionSizeCalcLogs() { return Collections.unmodifiableList(positionSizeCalcLogs); }
    public List<OrderRejectionLog> orderRejectionLogs() { return Collections.unmodifiableList(orderRejectionLogs); }
    public List<AssetChangeLog> assetChangeLogs() { return Collections.unmodifiableList(assetChangeLogs); }
    public List<TradeLog> tradeLogs() { return Collections.unmodifiableList(tradeLogs); }
}
