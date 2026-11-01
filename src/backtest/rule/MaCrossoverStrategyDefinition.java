package backtest.rule;

import backtest.engine.rule.FixedRiskManager;
import backtest.engine.rule.Filter;
import backtest.engine.rule.PassThroughFilter;
import backtest.engine.strategy.StrategyDefinition;
import backtest.strategy.MaCrossoverStrategy;

/**
 * StrategyDefinition 기반 MA 크로스오버 전략.
 * 빌더로 조합 가능하며, 추세 필터 추가 등 확장이 쉽다.
 */
public final class MaCrossoverStrategyDefinition {

    private MaCrossoverStrategyDefinition() {
    }

    /**
     * 기본 MA 크로스오버 (필터 없음).
     */
    public static StrategyDefinition create(int shortPeriod, int longPeriod,
                                           double stopLossPct, double takeProfitPct) {
        return create(shortPeriod, longPeriod, stopLossPct, takeProfitPct, null);
    }

    /**
     * MA 크로스오버 + 선택적 추세 필터.
     *
     * @param trendFilterPeriod null이면 필터 미적용, 0보다 크면 해당 기간 SMA 위에서만 롱 진입
     */
    public static StrategyDefinition create(int shortPeriod, int longPeriod,
                                           double stopLossPct, double takeProfitPct,
                                           Integer trendFilterPeriod) {
        return StrategyDefinition.builder()
                .name("MaCrossover_" + shortPeriod + "_" + longPeriod)
                .entryRule(new MaCrossoverEntryRule(shortPeriod, longPeriod))
                .exitRule(new MaCrossoverExitRule(shortPeriod, longPeriod))
                .filter(trendFilterPeriod != null && trendFilterPeriod > 0
                        ? new TrendFilter(trendFilterPeriod)
                        : PassThroughFilter.INSTANCE)
                .riskManager(new FixedRiskManager(stopLossPct, takeProfitPct))
                .build();
    }

    /**
     * EMA 기반 MA 크로스오버.
     */
    public static StrategyDefinition createWithEma(int shortPeriod, int longPeriod,
                                                  double stopLossPct, double takeProfitPct) {
        return StrategyDefinition.builder()
                .name("MaCrossoverEma_" + shortPeriod + "_" + longPeriod)
                .entryRule(new MaCrossoverEntryRule(shortPeriod, longPeriod, MaCrossoverStrategy.MaType.EMA))
                .exitRule(new MaCrossoverExitRule(shortPeriod, longPeriod, MaCrossoverStrategy.MaType.EMA))
                .riskManager(new FixedRiskManager(stopLossPct, takeProfitPct))
                .build();
    }
}
