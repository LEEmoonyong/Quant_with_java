package backtest.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * POST /api/backtest/compare 요청 DTO.
 * bars 또는 (symbol, timeframe, startDate, endDate) 중 하나 필수
 */
public record BacktestCompareRequestDto(
        @NotEmpty(message = "strategies는 비어있을 수 없습니다") List<@Valid @NotNull StrategyParamsDto> strategies,
        List<BarDto> bars,
        BacktestConfigDto config,
        String symbol,
        String timeframe,
        String startDate,
        String endDate
) {
    public boolean hasBars() {
        return bars != null && !bars.isEmpty();
    }

    public boolean useMarketData() {
        return symbol != null && !symbol.isBlank()
                && timeframe != null && !timeframe.isBlank()
                && startDate != null && !startDate.isBlank()
                && endDate != null && !endDate.isBlank();
    }
}
