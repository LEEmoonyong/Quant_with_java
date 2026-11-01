package backtest.api.dto;

import java.util.List;

/**
 * POST /api/backtest/multi-symbol 응답 DTO.
 */
public record MultiSymbolBacktestResponseDto(
        List<BacktestResponseDto> results
) {}
