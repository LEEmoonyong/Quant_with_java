package backtest.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/**
 * POST /api/backtest/event-driven 요청.
 * 기본 백테스트 요청 + 디버그 로그 포함 여부.
 */
public record EventDrivenBacktestRequestDto(
        @Valid @NotNull BacktestRequestDto request,
        boolean includeDebugLog
) {}
