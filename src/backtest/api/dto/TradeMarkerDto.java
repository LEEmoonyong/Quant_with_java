package backtest.api.dto;

/**
 * 캔들차트 위 매수/매도 마커용 DTO.
 */
public record TradeMarkerDto(
        String timestamp,
        String side,
        double price,
        double quantity,
        int tradeIndex,
        String label
) {}
