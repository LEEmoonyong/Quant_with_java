package backtest.api.dto;

import java.util.Map;

/**
 * 이벤트 기반 백테스트 응답. 결과 + 선택적 디버그 로그.
 */
public record EventDrivenBacktestResponseDto(
        BacktestResponseDto result,
        Map<String, Object> debugLog  // includeDebugLog=true일 때만 non-null
) {}
