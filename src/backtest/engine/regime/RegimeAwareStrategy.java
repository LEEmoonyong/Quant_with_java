package backtest.engine.regime;

import backtest.engine.Signal;
import backtest.engine.Strategy;
import backtest.engine.StrategyContext;
import backtest.engine.StrategySignal;
import backtest.engine.risk.MarketRegime;

/**
 * RegimeDetector + StrategySelector 조합으로 레짐별 전략을 적용하는 래퍼 전략.
 */
public final class RegimeAwareStrategy implements Strategy {

    private final RegimeDetector detector;
    private final StrategySelector selector;
    private final RegimeDetectorInput input;
    private final Strategy fallback;

    public RegimeAwareStrategy(RegimeDetector detector, StrategySelector selector,
                               RegimeDetectorInput input, Strategy fallback) {
        this.detector = detector;
        this.selector = selector;
        this.input = input != null ? input : RegimeDetectorInput.empty();
        this.fallback = fallback;
    }

    @Override
    public StrategySignal getSignal(StrategyContext ctx) {
        var bars = ctx.bars();
        int idx = ctx.currentIndex();
        if (idx < 0 || idx >= bars.size()) {
            return fallback != null ? fallback.getSignal(ctx) : new StrategySignal(Signal.HOLD);
        }
        MarketRegime regime = detector.detect(bars, idx, input);
        Strategy strategy = selector.selectStrategy(regime);
        if (strategy == null) return new StrategySignal(Signal.HOLD);
        return strategy.getSignal(ctx);
    }
}
