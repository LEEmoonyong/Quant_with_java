package backtest.api.dto;

import java.util.List;
import java.util.Map;

/**
 * POST /api/optimization 응답.
 */
public record OptimizationResponseDto(
        List<OptimizationRunDto> results
) {
}
