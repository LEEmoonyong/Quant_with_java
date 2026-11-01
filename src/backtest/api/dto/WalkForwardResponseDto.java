package backtest.api.dto;

import java.util.List;

import java.util.List;

/**
 * POST /api/walkforward 응답.
 */
public record WalkForwardResponseDto(
        String strategyType,
        List<WalkForwardPeriodDto> periods,
        Double averageValidationReturn,
        Double averageValidationSharpe,
        Double averageValidationMaxDrawdown,
        Double averageValidationScore,
        Integer totalValidationTrades
) {
    public WalkForwardResponseDto(String strategyType, List<WalkForwardPeriodDto> periods) {
        this(strategyType, periods, null, null, null, null, null);
    }
}
