package backtest.api.dto;

import java.util.List;

/**
 * 리스크 관리 요약. 결과 응답에 포함.
 */
public record RiskSummaryDto(
        int blockCount,
        int forceExitCount,
        List<String> triggeredRules
) {
    public static RiskSummaryDto empty() {
        return new RiskSummaryDto(0, 0, List.of());
    }
}
