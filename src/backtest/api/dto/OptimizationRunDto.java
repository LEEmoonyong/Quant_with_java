package backtest.api.dto;

import java.util.Map;

/**
 * 단일 최적화 실행 결과.
 */
public record OptimizationRunDto(
        Map<String, Object> params,
        MetricsSummaryDto inSample,
        MetricsSummaryDto outOfSample,
        double inSampleScore,
        Double outOfSampleScore
) {
}
