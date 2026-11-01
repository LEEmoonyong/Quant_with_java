package backtest.api.dto;

import java.util.Map;

/**
 * 디버그 로그 요약. 결과 응답에 포함.
 */
public record DebugSummaryDto(
        int totalEntries,
        boolean truncated,
        Map<String, Integer> eventTypeCounts
) {
    public static DebugSummaryDto empty() {
        return new DebugSummaryDto(0, false, Map.of());
    }
}
