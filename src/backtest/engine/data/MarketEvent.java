package backtest.engine.data;

import java.time.LocalDateTime;

/**
 * 시장 이벤트. 거래정지, 상장폐지, 종목교체 등.
 */
public sealed interface MarketEvent
        permits MarketEvent.TradingHalt, MarketEvent.Delisting, MarketEvent.SymbolChange {

    LocalDateTime effectiveDate();

    String symbol();

    /**
     * 거래정지.
     * endTime null = 해제 시점 미정.
     */
    record TradingHalt(
            String symbol,
            LocalDateTime startTime,
            LocalDateTime endTime,
            String reason
    ) implements MarketEvent {
        @Override
        public LocalDateTime effectiveDate() {
            return startTime;
        }
    }

    /**
     * 상장폐지.
     */
    record Delisting(
            String symbol,
            LocalDateTime delistDate,
            String reason
    ) implements MarketEvent {
        @Override
        public LocalDateTime effectiveDate() {
            return delistDate;
        }
    }

    /**
     * 종목 교체(상장폐지 후 신규 상장으로 이전 등).
     */
    record SymbolChange(
            String oldSymbol,
            String newSymbol,
            LocalDateTime effectiveDate
    ) implements MarketEvent {
        @Override
        public String symbol() {
            return oldSymbol;
        }
    }
}
