package backtest.engine;

/**
 * 전략이 반환하는 매매 신호와 관련 파라미터.
 */
public record StrategySignal(
        Signal signal,
        Double stopLossPct,
        Double takeProfitPct,
        Double trailingStopPct,
        Double positionSizePct,
        Boolean isShort     // null = 롱, true = 숏 진입/청산
) {
    public StrategySignal(Signal signal) {
        this(signal, null, null, null, 0.99, false);
    }

    public StrategySignal(Signal signal, Double stopLossPct, Double takeProfitPct) {
        this(signal, stopLossPct, takeProfitPct, null, 0.99, false);
    }

    public StrategySignal(Signal signal, Double stopLossPct, Double takeProfitPct, Double positionSizePct) {
        this(signal, stopLossPct, takeProfitPct, null, positionSizePct != null ? positionSizePct : 0.99, false);
    }

    public StrategySignal(Signal signal, Double stopLossPct, Double takeProfitPct, Double positionSizePct, boolean isShort) {
        this(signal, stopLossPct, takeProfitPct, null, positionSizePct != null ? positionSizePct : 0.99, isShort);
    }

    public boolean hasStopLoss() {
        return stopLossPct != null && stopLossPct > 0;
    }

    public boolean hasTakeProfit() {
        return takeProfitPct != null && takeProfitPct > 0;
    }

    public boolean hasTrailingStop() {
        return trailingStopPct != null && trailingStopPct > 0;
    }

    public boolean isShortSignal() {
        return Boolean.TRUE.equals(isShort);
    }
}
