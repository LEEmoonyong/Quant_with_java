package backtest.portfolio;

import java.time.LocalDateTime;

/**
 * 포트폴리오 거래 (진입→청산).
 */
public record PortfolioTrade(
        String symbol,
        PortfolioOrder entryOrder,
        PortfolioOrder exitOrder,
        double quantity,
        double pnl,
        double returnPct,
        LocalDateTime entryTime,
        LocalDateTime exitTime
) {
    public boolean isWinner() { return pnl > 0; }
}
