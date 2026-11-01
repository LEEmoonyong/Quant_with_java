package backtest.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * POST /api/backtest/multi-symbol 요청 DTO.
 * 여러 종목에 동일 전략 적용 후 결과 목록 반환
 */
public record MultiSymbolBacktestRequestDto(
        @NotEmpty(message = "symbols는 1개 이상 필요") List<String> symbols,
        @NotNull(message = "timeframe 필수") String timeframe,
        @NotNull(message = "startDate 필수") String startDate,
        @NotNull(message = "endDate 필수") String endDate,
        @Valid @NotNull StrategyParamsDto strategy,
        BacktestConfigDto config,
        RiskConfigDto riskConfig,
        RegimeConfigDto regimeConfig
) {}
