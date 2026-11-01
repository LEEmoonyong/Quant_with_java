package backtest.api.dto;

import java.time.LocalDate;

/**
 * 시장 데이터 로드 요청.
 */
public record MarketDataRequestDto(
        String symbol,
        String timeframe,
        String startDate,
        String endDate
) {
    public LocalDate parseStartDate() {
        return startDate != null && !startDate.isBlank() ? LocalDate.parse(startDate.trim()) : null;
    }

    public LocalDate parseEndDate() {
        return endDate != null && !endDate.isBlank() ? LocalDate.parse(endDate.trim()) : null;
    }
}
