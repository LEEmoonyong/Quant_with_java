package backtest.engine.regime;

import backtest.engine.Strategy;
import backtest.engine.StrategyContext;
import backtest.engine.StrategySignal;
import backtest.engine.risk.MarketRegime;

import java.util.EnumMap;
import java.util.Map;

/**
 * 시장 레짐에 따라 활성 전략을 선택.
 * <ul>
 *   <li>BULL: 추세추종 전략</li>
 *   <li>SIDEWAYS: Mean reversion 전략</li>
 *   <li>BEAR: 현금 비중 확대 또는 숏 전략</li>
 *   <li>HIGH_VOLATILITY: 보수적 전략 또는 현금</li>
 *   <li>UNKNOWN: 기본 전략</li>
 * </ul>
 */
public interface StrategySelector {

    /**
     * 현재 레짐에 해당하는 전략 반환.
     *
     * @param regime 시장 레짐
     * @return 해당 레짐에서 사용할 전략. null이면 HOLD 신호로 간주.
     */
    Strategy selectStrategy(MarketRegime regime);

    /**
     * 레짐 감지 없이 고정 전략 사용 시,
     * RegimeDetector + StrategySelector 조합의 편의 래퍼.
     */
    static Strategy wrap(RegimeDetector detector, StrategySelector selector,
                         RegimeDetectorInput input, Strategy fallback) {
        return new RegimeAwareStrategy(detector, selector, input, fallback);
    }

    /**
     * Map 기반 전략 선택기.
     */
    static StrategySelector fromMap(Map<MarketRegime, Strategy> mapping) {
        return new MapBasedStrategySelector(mapping);
    }

    /**
     * 기본 매핑: BULL=추세추종, SIDEWAYS=평균회귀, BEAR=현금(hold), HIGH_VOL=현금, UNKNOWN=fallback
     */
    static StrategySelector defaultMapping(Strategy trendFollowing, Strategy meanReversion,
                                           Strategy shortStrategy, Strategy fallback) {
        Map<MarketRegime, Strategy> m = new EnumMap<>(MarketRegime.class);
        m.put(MarketRegime.BULL, trendFollowing != null ? trendFollowing : fallback);
        m.put(MarketRegime.SIDEWAYS, meanReversion != null ? meanReversion : fallback);
        m.put(MarketRegime.BEAR, shortStrategy != null ? shortStrategy : fallback);
        m.put(MarketRegime.HIGH_VOLATILITY, fallback);  // 현금 유지
        m.put(MarketRegime.UNKNOWN, fallback);
        return fromMap(m);
    }
}
