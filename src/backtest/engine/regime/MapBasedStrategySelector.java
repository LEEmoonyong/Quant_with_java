package backtest.engine.regime;

import backtest.engine.Strategy;
import backtest.engine.risk.MarketRegime;

import java.util.Map;

/**
 * Map 기반 전략 선택기.
 */
public final class MapBasedStrategySelector implements StrategySelector {

    private final Map<MarketRegime, Strategy> mapping;

    public MapBasedStrategySelector(Map<MarketRegime, Strategy> mapping) {
        this.mapping = Map.copyOf(mapping);
    }

    @Override
    public Strategy selectStrategy(MarketRegime regime) {
        Strategy s = mapping.get(regime);
        return s != null ? s : mapping.get(MarketRegime.UNKNOWN);
    }
}
