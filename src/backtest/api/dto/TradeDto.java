package backtest.api.dto;

import java.time.temporal.ChronoUnit;

/**
 * 거래 내역 DTO. BacktestResponseDto.trades에 포함.
 */
public record TradeDto(
        String symbol,
        String side,
        String entryTime,
        String exitTime,
        double entryPrice,
        double exitPrice,
        double quantity,
        double pnl,
        double pnlPct,
        double entryFee,
        double exitFee,
        double borrowFee,
        long holdingDays,
        boolean isForceClose,
        String status
) {
    public TradeDto(String symbol, String side, String entryTime, String exitTime,
                    double entryPrice, double exitPrice, double quantity,
                    double pnl, double pnlPct, double entryFee, double exitFee, double borrowFee) {
        this(symbol, side, entryTime, exitTime, entryPrice, exitPrice, quantity,
                pnl, pnlPct, entryFee, exitFee, borrowFee, 0, false, "청산완료");
    }
}
