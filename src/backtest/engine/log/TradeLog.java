package backtest.engine.log;

import backtest.engine.Trade;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 거래별 통합 로그. 진입/청산 결정, 실행 추적, 자산 변화 연결.
 */
public record TradeLog(
        int tradeIndex,
        Trade trade,
        DecisionTrace entryDecision,
        DecisionTrace exitDecision,
        PositionSizeCalcLog positionSizeCalc,
        List<ExecutionTrace> executionTraces,
        List<AssetChangeLog> assetChanges
) {
    public TradeLog(int tradeIndex, Trade trade, DecisionTrace entryDecision, DecisionTrace exitDecision) {
        this(tradeIndex, trade, entryDecision, exitDecision, null, List.of(), List.of());
    }
}
