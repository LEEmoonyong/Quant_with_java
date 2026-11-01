package backtest.engine;

import java.util.Optional;

/**
 * 종목 + Bar + 메타데이터. 상장폐지 종목 포함 지원.
 */
public record SymbolBar(
        String symbol,
        Bar bar,
        BarMetadata metadata
) {
    public SymbolBar(String symbol, Bar bar) {
        this(symbol, bar, BarMetadata.of(symbol));
    }

    public String symbol() {
        return symbol;
    }

    public Bar bar() {
        return bar;
    }

    public boolean isDelisted() {
        return metadata != null && metadata.isDelisted();
    }

    public boolean isLastBar() {
        return metadata != null && metadata.isLastBar();
    }

    public Optional<BarMetadata> metadataOpt() {
        return Optional.ofNullable(metadata);
    }
}
