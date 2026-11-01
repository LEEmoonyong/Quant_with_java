package backtest.engine.log;

import backtest.engine.Signal;
import backtest.engine.StrategySignal;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 바별 전략 신호 로그.
 */
public record SignalLog(
        int barIndex,
        LocalDateTime timestamp,
        Signal signal,
        Double stopLossPct,
        Double takeProfitPct,
        Double positionSizePct,
        boolean isShort,
        Map<String, Object> extraValues
) {
    public static SignalLog from(int barIndex, LocalDateTime timestamp, StrategySignal sig) {
        if (sig == null) {
            return new SignalLog(barIndex, timestamp, Signal.HOLD, null, null, null, false, Map.of());
        }
        return new SignalLog(
                barIndex, timestamp,
                sig.signal(),
                sig.stopLossPct(),
                sig.takeProfitPct(),
                sig.positionSizePct(),
                sig.isShortSignal(),
                Map.of()
        );
    }

    public SignalLog withExtra(String key, Object value) {
        var m = extraValues != null ? new java.util.HashMap<>(extraValues) : new java.util.HashMap<String, Object>();
        m.put(key, value);
        return new SignalLog(barIndex, timestamp, signal, stopLossPct, takeProfitPct, positionSizePct, isShort, Map.copyOf(m));
    }
}
