package backtest.api.dto;

/**
 * 자산 곡선 한 점 (차트/드로다운 계산용).
 */
public record EquityPointDto(
        String timestamp,
        double equity,
        double cash,
        double positionValue,
        double drawdownPercent
) {}
