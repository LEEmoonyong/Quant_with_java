package backtest.engine.strategy;

import backtest.engine.Strategy;
import backtest.engine.StrategyContext;
import backtest.engine.StrategySignal;
import backtest.engine.signal.SignalGenerator;

/**
 * SignalGenerator를 기존 Strategy 인터페이스에 맞춘 어댑터.
 * 기존 BacktestEngine, StrategyComparisonService 등 Strategy를 사용하는 코드와의 호환을 유지한다.
 */
public final class StrategyAdapter implements Strategy {

    private final SignalGenerator signalGenerator;

    public StrategyAdapter(SignalGenerator signalGenerator) {
        this.signalGenerator = signalGenerator;
    }

    public StrategyAdapter(StrategyDefinition definition) {
        this(definition.toSignalGenerator());
    }

    @Override
    public StrategySignal getSignal(StrategyContext ctx) {
        return signalGenerator.getSignal(ctx);
    }

    @Override
    public String name() {
        return signalGenerator.name();
    }
}
