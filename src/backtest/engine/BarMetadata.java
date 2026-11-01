package backtest.engine;

import java.time.LocalDateTime;

/**
 * Bar 메타데이터. Survivorship bias 방지용.
 */
public record BarMetadata(
        String symbol,
        boolean isDelisted,
        boolean isLastBar,
        LocalDateTime delistDate
) {
    public BarMetadata(String symbol) {
        this(symbol, false, false, null);
    }

    public BarMetadata(String symbol, boolean isDelisted, boolean isLastBar) {
        this(symbol, isDelisted, isLastBar, null);
    }

    public static BarMetadata of(String symbol) {
        return new BarMetadata(symbol);
    }

    public static BarMetadata delisted(String symbol, LocalDateTime delistDate) {
        return new BarMetadata(symbol, true, true, delistDate);
    }
}
