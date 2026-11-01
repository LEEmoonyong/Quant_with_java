package backtest.api.dto;

import java.util.Map;

/**
 * 시장 레짐 전략 전환 설정.
 * BULL=추세추종, SIDEWAYS=평균회귀, BEAR=현금/숏, fallback=기본전략
 */
public record RegimeConfigDto(
        boolean enabled,
        String trendStrategyType,
        Map<String, Object> trendParams,
        String meanReversionStrategyType,
        Map<String, Object> meanReversionParams,
        Integer maPeriod,
        Double volatilityThreshold
) {
    public static RegimeConfigDto disabled() {
        return new RegimeConfigDto(false, null, null, null, null, null, null);
    }
}
