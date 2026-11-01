package backtest.portfolio;

import java.util.List;
import java.util.Map;

/**
 * 포트폴리오 설정.
 */
public record PortfolioConfig(
        double initialCapital,
        List<String> targetUniverse,
        int maxPositions,
        double maxSymbolWeightPct,
        Map<String, Double> maxSectorWeightPct,
        RebalanceSchedule rebalanceSchedule,
        AllocationType allocationType,
        double allocationParam,
        Double maxPortfolioDrawdownPct,
        double feeRate,
        double slippageRate
) {
    public int maxPositions() { return maxPositions <= 0 ? 999 : maxPositions; }
    public double maxSymbolWeightPct() { return maxSymbolWeightPct <= 0 ? 100.0 : maxSymbolWeightPct; }

    public double getMaxSectorWeight(String sector) {
        return maxSectorWeightPct != null && maxSectorWeightPct.containsKey(sector)
                ? maxSectorWeightPct.get(sector) : 100.0;
    }

    public enum AllocationType { FIXED_AMOUNT, FIXED_RATIO }
}
