package backtest.api.dto;

import java.util.Map;

/**
 * 레짐 필터 요약. 결과 응답에 포함.
 */
public record RegimeSummaryDto(
        int regimeChangeCount,
        Map<String, Integer> regimeDistribution
) {
    public static RegimeSummaryDto empty() {
        return new RegimeSummaryDto(0, Map.of());
    }
}
