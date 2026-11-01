package backtest.api.dto;

import java.util.List;

/**
 * POST /api/backtest/compare 응답 DTO.
 * 각 전략별 전체 BacktestResponseDto (equityCurve, extendedMetrics, trades 포함).
 */
public record BacktestCompareResponseDto(
        List<BacktestResponseDto> results
) {
}
