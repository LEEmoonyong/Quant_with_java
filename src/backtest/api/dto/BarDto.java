package backtest.api.dto;

import java.time.LocalDateTime;

/**
 * OHLCV 봉 데이터 DTO.
 */
public record BarDto(
        LocalDateTime timestamp,
        double open,
        double high,
        double low,
        double close,
        long volume
) {
}
