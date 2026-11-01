package backtest.api.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.Map;

/**
 * POST /api/optimization 요청.
 */
public record OptimizationRequestDto(
        @NotNull String strategyType,
        @NotEmpty List<BarDto> bars,
        BacktestConfigDto config,
        String searchType,
        Integer randomTrials,
        Integer topN,
        Double trainRatio,
        Map<String, List<?>> paramGrid,
        /** BUILDER 타입일 때 strategyId (params.strategyId) */
        Map<String, Object> params
) {
    public OptimizationRequestDto {
        params = params != null ? params : Map.of();
    }
}
