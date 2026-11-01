package backtest.engine.signal;

import backtest.engine.Signal;
import backtest.engine.StrategyContext;
import backtest.engine.StrategySignal;
import backtest.engine.rule.Filter;
import backtest.engine.rule.RiskManager;
import backtest.engine.rule.RiskParams;
import backtest.engine.strategy.StrategyDefinition;

/**
 * StrategyDefinition 기반 복합 신호 생성기.
 * EntryRule + ExitRule + Filter를 조합하고, RiskManager로 파라미터를 부여한다.
 */
public final class CompositeSignalGenerator implements SignalGenerator {

    private final StrategyDefinition definition;

    public CompositeSignalGenerator(StrategyDefinition definition) {
        this.definition = definition;
    }

    @Override
    public StrategySignal getSignal(StrategyContext ctx) {
        if (ctx.hasPosition()) {
            return evaluateExit(ctx);
        } else {
            return evaluateEntry(ctx);
        }
    }

    @Override
    public String name() {
        return definition.name();
    }

    private StrategySignal evaluateEntry(StrategyContext ctx) {
        for (Filter f : definition.filters()) {
            if (!f.allow(ctx)) {
                return new StrategySignal(Signal.HOLD);
            }
        }

        Signal entry = definition.entryRule().evaluate(ctx);
        if (entry == Signal.HOLD || entry == Signal.SELL || entry == Signal.COVER) {
            return new StrategySignal(Signal.HOLD);
        }

        boolean isShort = (entry == Signal.SHORT);
        Signal effectiveSignal = isShort ? Signal.SHORT : Signal.BUY;

        RiskParams params = definition.riskManager() != null
                ? definition.riskManager().compute(ctx, effectiveSignal)
                : RiskParams.noRisk();

        return new StrategySignal(
                effectiveSignal,
                params.stopLossPct(),
                params.takeProfitPct(),
                params.positionSizePct(),
                isShort
        );
    }

    private StrategySignal evaluateExit(StrategyContext ctx) {
        Signal exit = definition.exitRule().evaluate(ctx);
        if (exit == Signal.HOLD) {
            return new StrategySignal(Signal.HOLD);
        }
        return new StrategySignal(exit);
    }
}
