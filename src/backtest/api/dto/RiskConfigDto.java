package backtest.api.dto;

import java.util.Map;

/**
 * 리스크 엔진 설정 DTO.
 */
public record RiskConfigDto(
        Double perSymbolLossLimit,
        Double dailyLossLimit,
        Double dailyLossLimitPct,
        Integer consecutiveLossLimit,
        Double volatilityThreshold,
        Double volatilitySpikeMultiplier,
        Integer maxPositionCount,
        Double maxSymbolWeightPct,
        Double maxSectorWeightPct,
        String[] blockedRegimes,
        Double portfolioMddLimitPct,
        Boolean portfolioMddForceExit,
        Double circuitBreakerDailyLossPct,
        Double circuitBreakerMddPct,
        Integer regimeLookback,
        Integer volatilityLookback
) {
    public static RiskConfigDto disabled() {
        return new RiskConfigDto(null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null);
    }
}
