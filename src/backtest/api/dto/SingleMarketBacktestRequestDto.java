package backtest.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * POST /api/backtest - 단일 전략 백테스트(동기)용 시장데이터 전용 요청 DTO.
 * <p>
 * - 일반 전략: symbol 필수
 * - BUILDER 전략: symbol 없이도 가능 (서버에서 유니버스 해석)
 */
public record SingleMarketBacktestRequestDto(
        @Valid @NotNull StrategyParamsDto strategy,
        BacktestConfigDto config,
        String symbol,
        @NotBlank String interval,
        @NotBlank String startDate,
        @NotBlank String endDate
) {
}

