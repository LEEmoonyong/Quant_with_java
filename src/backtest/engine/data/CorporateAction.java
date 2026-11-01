package backtest.engine.data;

import java.time.LocalDateTime;

/**
 * 기업 행사. 배당, 액면분할 등.
 */
public sealed interface CorporateAction permits CorporateAction.Dividend, CorporateAction.StockSplit {

    LocalDateTime effectiveDate();

    String symbol();

    /**
     * 배당.
     * exDate: 배당락일, payDate: 배당지급일.
     */
    record Dividend(
            String symbol,
            LocalDateTime exDate,
            LocalDateTime payDate,
            double amountPerShare,
            String currency
    ) implements CorporateAction {
        @Override
        public LocalDateTime effectiveDate() {
            return exDate;
        }
    }

    /**
     * 액면분할. ratio=2.0 → 2-for-1 (1주가 2주로).
     */
    record StockSplit(
            String symbol,
            LocalDateTime exDate,
            double ratio,
            String direction
    ) implements CorporateAction {
        /** 2-for-1 split → ratio=2.0, direction="2:1" */
        public StockSplit(String symbol, LocalDateTime exDate, double ratio) {
            this(symbol, exDate, ratio, ratio >= 1 ? (int) ratio + ":1" : "1:" + (int) (1.0 / ratio));
        }

        @Override
        public LocalDateTime effectiveDate() {
            return exDate;
        }
    }
}
