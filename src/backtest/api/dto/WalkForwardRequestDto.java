package backtest.api.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.Map;

/**
 * POST /api/walkforward 요청.
 */
public record WalkForwardRequestDto(
        @NotNull String strategyType,
        @NotEmpty List<BarDto> bars,
        BacktestConfigDto config,
        String windowType,
        Integer trainSize,
        Integer validationSize,
        Integer stepSize,
        Map<String, List<?>> paramGrid,
        /** BUILDER 타입일 때 strategyId (params.strategyId) */
        Map<String, Object> params,
        /** GRID | RANDOM. 기본 GRID */
        String searchType,
        /** RANDOM 시 시도 수 */
        Integer randomTrials,
        /** 구간별 상위 N개 중 1개 선택. 기본 1 */
        Integer topN
) {
    public WalkForwardRequestDto {
        params = params != null ? params : Map.of();
    }
}
