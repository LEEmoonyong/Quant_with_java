package backtest.api.dto;

import java.util.Map;

/**
 * Walk-Forward 구간 결과.
 */
public record WalkForwardPeriodDto(
        int periodIndex,
        MetricsSummaryDto train,
        MetricsSummaryDto validation,
        Map<String, Object> bestParams,
        Double trainScore,
        Double validationScore,
        /** 하위 호환: bestParams의 문자열 표현 */
        String bestParamsStr
) {
    public WalkForwardPeriodDto(int periodIndex, MetricsSummaryDto train, MetricsSummaryDto validation,
                                Map<String, Object> bestParams, Double trainScore, Double validationScore) {
        this(periodIndex, train, validation, bestParams, trainScore, validationScore,
                bestParams != null ? bestParams.toString() : null);
    }
}
