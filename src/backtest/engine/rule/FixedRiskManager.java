package backtest.engine.rule;

import backtest.engine.Signal;
import backtest.engine.StrategyContext;

/**
 * 고정 리스크 파라미터를 반환하는 RiskManager.
 */
public record FixedRiskManager(double stopLossPct, double takeProfitPct, double positionSizePct)
        implements RiskManager {

    public FixedRiskManager(double stopLossPct, double takeProfitPct) {
        this(stopLossPct, takeProfitPct, 0.99);
    }

    @Override
    public RiskParams compute(StrategyContext ctx, Signal signal) {
        return RiskParams.of(stopLossPct, takeProfitPct, positionSizePct);
    }
}
