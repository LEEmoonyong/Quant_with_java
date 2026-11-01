package backtest.api.dto;

import java.util.List;
import java.util.Map;

/**
 * 포트폴리오 설정 DTO.
 */
public record PortfolioConfigDto(
        Double initialCapital,
        List<String> targetUniverse,
        Integer maxPositions,
        Double maxSymbolWeightPct,
        Map<String, Double> maxSectorWeightPct,
        String rebalanceSchedule,
        String allocationType,
        Double allocationParam,
        Double maxPortfolioDrawdownPct,
        Double feeRate,
        Double slippageRate
) {
}
