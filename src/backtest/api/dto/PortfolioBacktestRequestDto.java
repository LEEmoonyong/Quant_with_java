package backtest.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.Map;

/**
 * POST /api/portfolio/backtest 요청.
 */
public record PortfolioBacktestRequestDto(
        @NotEmpty(message = "barsBySymbol은 비어있을 수 없습니다")
        Map<String, List<BarDto>> barsBySymbol,

        Map<String, String> symbolToSector,

        PortfolioConfigDto config
) {}
