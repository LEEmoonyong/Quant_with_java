package backtest.api.dto;

/**
 * 상세 거래 로그. exitReason: EXIT_RULE | STOP_LOSS | TAKE_PROFIT | TRAILING_STOP | END_OF_TEST
 */
public record TradeLogDto(
        String tradeId,
        String entryTime,
        String exitTime,
        double entryPrice,
        double exitPrice,
        double quantity,
        double grossPnl,
        double netPnl,
        double returnPercent,
        int barsHeld,
        Double mfePercent,
        Double maePercent,
        String exitReason,
        String side
) {}
