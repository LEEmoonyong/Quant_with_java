package backtest.api.dto;

/**
 * 드로다운 곡선 한 점.
 */
public record DrawdownPointDto(
        String timestamp,
        double drawdownPercent
) {}
