package backtest.api.dto;

/**
 * 차트용 캔들 DTO. timestamp는 ISO-8601 문자열.
 */
public record CandleDto(
        String timestamp,
        double open,
        double high,
        double low,
        double close,
        long volume
) {}
